package com.docvault.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** 轻量缩放视图：双击切换、双指缩放、单指拖动，带边界约束。无第三方依赖。 */
public class ZoomImageView extends ImageView {
    private static final float MAX_FACTOR = 6f;

    private final Matrix matrix = new Matrix();
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;

    private float baseScale = 1f;
    private float currentScale = 1f;
    private float lastX;
    private float lastY;

    public ZoomImageView(Context context) {
        this(context, null);
    }

    public ZoomImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.MATRIX);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                applyScale(detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                float target = currentScale > baseScale * 1.4f
                        ? baseScale : Math.min(MAX_FACTOR, baseScale * 2.5f);
                applyScale(target / currentScale, e.getX(), e.getY());
                return true;
            }
        });
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            resetView();
        }
    }

    @Override
    public void setImageBitmap(Bitmap bm) {
        super.setImageBitmap(bm);
        resetView();
    }

    /** 复位为适配屏幕的居中显示。布局尚未完成时由 onSizeChanged 再次触发。 */
    public void resetView() {
        Drawable d = getDrawable();
        if (d == null || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        float iw = d.getIntrinsicWidth();
        float ih = d.getIntrinsicHeight();
        if (iw <= 0 || ih <= 0) {
            return;
        }
        baseScale = Math.min(getWidth() / iw, getHeight() / ih);
        currentScale = baseScale;
        matrix.reset();
        matrix.setScale(baseScale, baseScale);
        matrix.postTranslate((getWidth() - iw * baseScale) / 2f,
                (getHeight() - ih * baseScale) / 2f);
        setImageMatrix(matrix);
    }

    private void applyScale(float factor, float px, float py) {
        float target = currentScale * factor;
        float max = baseScale * MAX_FACTOR;
        if (target < baseScale) {
            target = baseScale;
        }
        if (target > max) {
            target = max;
        }
        float f = target / currentScale;
        if (Math.abs(f - 1f) < 0.001f) {
            return;
        }
        matrix.postScale(f, f, px, py);
        currentScale = target;
        constrain();
    }

    /** 放大时不允许把图像拖出屏幕；缩小时居中。 */
    private void constrain() {
        Drawable d = getDrawable();
        if (d == null) {
            return;
        }
        float[] v = new float[9];
        matrix.getValues(v);
        float iw = d.getIntrinsicWidth() * currentScale;
        float ih = d.getIntrinsicHeight() * currentScale;
        float w = getWidth();
        float h = getHeight();
        float tx = v[Matrix.MTRANS_X];
        float ty = v[Matrix.MTRANS_Y];
        if (iw <= w) {
            tx = (w - iw) / 2f;
        } else {
            tx = Math.max(w - iw, Math.min(0f, tx));
        }
        if (ih <= h) {
            ty = (h - ih) / 2f;
        } else {
            ty = Math.max(h - ih, Math.min(0f, ty));
        }
        v[Matrix.MTRANS_X] = tx;
        v[Matrix.MTRANS_Y] = ty;
        matrix.setValues(v);
        setImageMatrix(matrix);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        boolean handled = scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            lastX = event.getX();
            lastY = event.getY();
        } else if (action == MotionEvent.ACTION_MOVE && !scaleDetector.isInProgress()
                && event.getPointerCount() == 1) {
            matrix.postTranslate(event.getX() - lastX, event.getY() - lastY);
            lastX = event.getX();
            lastY = event.getY();
            constrain();
            handled = true;
        }
        return handled || super.onTouchEvent(event);
    }
}
