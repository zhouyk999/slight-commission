package com.docvault.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;

public class PreviewActivity extends Activity {
    private static final int MAX_TEXT_BYTES = 2 * 1024 * 1024;
    private static final double PDF_PIXEL_BUDGET = 8_000_000.0;

    private VaultStore store;
    private FileEntry entry;
    private ZoomImageView imageView;
    private ScrollView textScroll;
    private TextView textView;
    private TextView message;
    private View pdfBar;
    private TextView pageLabel;

    private ParcelFileDescriptor pdfFd;
    private PdfRenderer pdfRenderer;
    private int pageIndex;
    private int pageCount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_preview);

        imageView = findViewById(R.id.ivImage);
        textScroll = findViewById(R.id.svText);
        textView = findViewById(R.id.tvText);
        message = findViewById(R.id.tvMessage);
        pdfBar = findViewById(R.id.pdfBar);
        pageLabel = findViewById(R.id.tvPage);

        findViewById(R.id.btnClose).setOnClickListener(v -> finish());
        findViewById(R.id.btnOpenExternal).setOnClickListener(v -> openWithOtherApp());
        findViewById(R.id.btnPrev).setOnClickListener(v -> renderPdf(pageIndex - 1));
        findViewById(R.id.btnNext).setOnClickListener(v -> renderPdf(pageIndex + 1));

        store = new VaultStore(this);
        entry = store.findFile(getIntent().getLongExtra("file_id", -1));
        TextView name = findViewById(R.id.tvFileName);
        if (entry == null) {
            name.setText(R.string.file_missing);
            showMessage(getString(R.string.file_missing));
            return;
        }
        name.setText(entry.name);
        File file = store.fileOf(entry);
        if (!file.exists() || file.length() == 0) {
            showMessage(getString(R.string.file_missing));
            return;
        }

        try {
            switch (entry.kind()) {
                case FileEntry.KIND_IMAGE:
                    showImage(file);
                    break;
                case FileEntry.KIND_TEXT:
                    showText(file);
                    break;
                case FileEntry.KIND_PDF:
                    showPdf(file);
                    break;
                case FileEntry.KIND_OFFICE:
                    try {
                        showOffice(file);
                    } catch (Exception e) {
                        showMessage(getString(R.string.office_error));
                    }
                    break;
                default:
                    showMessage(getString(R.string.unsupported));
            }
        } catch (Exception e) {
            showMessage(getString(R.string.preview_error));
        }
    }

    private void showImage(File file) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        if (opts.outWidth <= 0 || opts.outHeight <= 0) {
            showMessage(getString(R.string.preview_error));
            return;
        }
        DisplayMetrics metrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(metrics);
        // 按屏幕短边 2 倍采样：放大后仍有细节，同时避免超大图 OOM
        int limit = Math.max(1600, Math.min(metrics.widthPixels, metrics.heightPixels) * 2);
        int sample = 1;
        while (opts.outWidth / sample > limit || opts.outHeight / sample > limit) {
            if (sample > 1 << 28) {
                break;
            }
            sample *= 2;
        }
        opts.inJustDecodeBounds = false;
        opts.inSampleSize = sample;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        if (bitmap == null) {
            showMessage(getString(R.string.preview_error));
            return;
        }
        setBitmap(bitmap);
    }

    private void showText(File file) throws Exception {
        int toRead = (int) Math.min(file.length(), MAX_TEXT_BYTES);
        byte[] data = new byte[toRead];
        int total = 0;
        try (FileInputStream in = new FileInputStream(file)) {
            while (total < toRead) {
                int n = in.read(data, total, toRead - total);
                if (n == -1) {
                    break;
                }
                total += n;
            }
        }
        String content = new String(data, 0, total, StandardCharsets.UTF_8);
        if (file.length() > MAX_TEXT_BYTES) {
            content += "\n\n—— " + getString(R.string.text_truncated);
        }
        textView.setText(TextUtils.isEmpty(content) ? "（空文件）" : content);
        textScroll.setVisibility(View.VISIBLE);
        message.setVisibility(View.GONE);
    }

    /** docx/xlsx/pptx：只提取文字，完整排版交给「其他应用打开」。 */
    private void showOffice(File file) throws Exception {
        String text = OfficeReader.read(file, entry.name);
        if (TextUtils.isEmpty(text)) {
            showMessage(getString(R.string.office_empty));
            return;
        }
        textView.setText(text);
        textScroll.setVisibility(View.VISIBLE);
        message.setVisibility(View.GONE);
    }

    private void showPdf(File file) throws Exception {
        pdfFd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        pdfRenderer = new PdfRenderer(pdfFd);
        pageCount = pdfRenderer.getPageCount();
        if (pageCount == 0) {
            showMessage("PDF 不包含页面");
            return;
        }
        pdfBar.setVisibility(View.VISIBLE);
        renderPdf(0);
    }

    private void renderPdf(int index) {
        if (pdfRenderer == null || index < 0 || index >= pageCount) {
            return;
        }
        PdfRenderer.Page page = null;
        try {
            page = pdfRenderer.openPage(index);
            DisplayMetrics metrics = new DisplayMetrics();
            getWindowManager().getDefaultDisplay().getMetrics(metrics);
            double pw = page.getWidth();
            double ph = page.getHeight();
            if (pw <= 0 || ph <= 0) {
                throw new IllegalStateException("页面尺寸无效");
            }
            // PdfRenderer 的页面尺寸是 72 DPI 的点数，必须按屏幕像素密度放大渲染
            double scale = Math.min((metrics.widthPixels * 2.0) / pw,
                    (metrics.heightPixels * 2.0) / ph);
            scale = Math.max(scale, 2.0);
            double budget = Math.sqrt(PDF_PIXEL_BUDGET / (pw * ph));
            scale = Math.min(scale, budget);
            scale = Math.min(scale, 4.0);

            Bitmap bitmap = renderPage(page, scale);
            if (bitmap == null) {
                bitmap = renderPage(page, 2.0);
            }
            if (bitmap == null) {
                showMessage(getString(R.string.preview_error));
                return;
            }
            setBitmap(bitmap);
            pageIndex = index;
            pageLabel.setText(getString(R.string.page, index + 1, pageCount));
        } catch (Exception e) {
            showMessage(getString(R.string.preview_error));
        } finally {
            if (page != null) {
                try {
                    page.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** 渲染失败（多为内存不足）时逐级减半重试。 */
    private Bitmap renderPage(PdfRenderer.Page page, double scale) {
        int width = Math.max(1, (int) (page.getWidth() * scale));
        int height = Math.max(1, (int) (page.getHeight() * scale));
        Bitmap bitmap = null;
        try {
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return bitmap;
        } catch (OutOfMemoryError | RuntimeException e) {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
            if (scale <= 1.01) {
                return null;
            }
            return renderPage(page, Math.max(1.0, scale / 2.0));
        }
    }

    private void setBitmap(Bitmap bitmap) {
        Drawable old = imageView.getDrawable();
        imageView.setImageBitmap(bitmap);
        if (old instanceof BitmapDrawable) {
            Bitmap oldBitmap = ((BitmapDrawable) old).getBitmap();
            if (oldBitmap != null && oldBitmap != bitmap && !oldBitmap.isRecycled()) {
                oldBitmap.recycle();
            }
        }
        imageView.setVisibility(View.VISIBLE);
        message.setVisibility(View.GONE);
        maybeShowZoomHint();
    }

    private void maybeShowZoomHint() {
        SharedPreferences prefs = getSharedPreferences("docvault_ui", MODE_PRIVATE);
        if (!prefs.getBoolean("zoom_hint_shown", false)) {
            Toast.makeText(this, R.string.zoom_hint, Toast.LENGTH_LONG).show();
            prefs.edit().putBoolean("zoom_hint_shown", true).apply();
        }
    }

    /** 交给系统浏览器 / WPS 等应用打开，作为内置预览清晰度的兜底。 */
    private void openWithOtherApp() {
        if (entry == null) {
            return;
        }
        File file = store.fileOf(entry);
        if (!file.exists() || file.length() == 0) {
            showMessage(getString(R.string.file_missing));
            return;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(ShareProvider.uriFor(entry.id), entry.bestMime());
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(intent, getString(R.string.open_external)));
        } catch (Exception e) {
            Toast.makeText(this, R.string.no_open_app, Toast.LENGTH_SHORT).show();
        }
    }

    private void showMessage(String text) {
        message.setText(text);
        message.setVisibility(View.VISIBLE);
        imageView.setVisibility(View.GONE);
        textScroll.setVisibility(View.GONE);
        pdfBar.setVisibility(View.GONE);
    }

    @Override
    protected void onDestroy() {
        if (pdfRenderer != null) {
            try {
                pdfRenderer.close();
            } catch (Exception ignored) {
            }
            pdfRenderer = null;
        }
        if (pdfFd != null) {
            try {
                pdfFd.close();
            } catch (Exception ignored) {
            }
            pdfFd = null;
        }
        if (imageView != null && imageView.getDrawable() instanceof BitmapDrawable) {
            Bitmap bitmap = ((BitmapDrawable) imageView.getDrawable()).getBitmap();
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
        super.onDestroy();
    }
}
