package com.docvault.app;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Office Open XML 轻量文本提取器。
 * docx/xlsx/pptx 本质是 zip + XML，直接用系统自带的解析器读取，不引入第三方库。
 * 只提取文字，图片位置以 [图片] 标记；完整排版请用「其他应用打开」。
 */
public final class OfficeReader {
    private static final int MAX_CHARS = 1_500_000;
    private static final int MAX_SHEETS = 20;
    private static final int MAX_SLIDES = 60;

    private OfficeReader() {
    }

    public static String read(File file, String displayName) throws Exception {
        String name = displayName == null ? "" : displayName.toLowerCase(Locale.US);
        if (!name.endsWith(".docx") && !name.endsWith(".xlsx") && !name.endsWith(".pptx")) {
            throw new IOException("不支持的 Office 格式");
        }
        try (ZipFile zip = new ZipFile(file)) {
            if (name.endsWith(".docx")) {
                return readDocx(zip);
            }
            if (name.endsWith(".xlsx")) {
                return readXlsx(zip);
            }
            return readPptx(zip);
        }
    }

    private static boolean isTag(XmlPullParser p, String local) {
        String n = p.getName();
        return n != null && (n.equals(local) || n.endsWith(":" + local));
    }

    private static XmlPullParser newParser(InputStream in) throws Exception {
        XmlPullParser p = Xml.newPullParser();
        p.setInput(in, "UTF-8");
        return p;
    }

    private static String tidy(StringBuilder sb) {
        return sb.toString().replaceAll("\n{3,}", "\n\n").trim();
    }

    /** 段落、表格、换行与图片标记。 */
    private static String readDocx(ZipFile zip) throws Exception {
        ZipEntry entry = zip.getEntry("word/document.xml");
        if (entry == null) {
            throw new IOException("文档内容缺失");
        }
        StringBuilder sb = new StringBuilder();
        try (InputStream in = zip.getInputStream(entry)) {
            XmlPullParser p = newParser(in);
            int paraStart = -1;
            int cellStart = -1;
            boolean inText = false;
            int event = p.getEventType();
            while (event != XmlPullParser.END_DOCUMENT && sb.length() < MAX_CHARS) {
                if (event == XmlPullParser.START_TAG) {
                    if (isTag(p, "p")) {
                        paraStart = sb.length();
                    } else if (isTag(p, "tc")) {
                        cellStart = sb.length();
                    } else if (isTag(p, "t")) {
                        inText = true;
                    } else if (isTag(p, "tab")) {
                        sb.append('\t');
                    } else if (isTag(p, "br") || isTag(p, "cr")) {
                        sb.append('\n');
                    } else if (isTag(p, "drawing") || isTag(p, "pict")) {
                        sb.append("[图片]");
                    }
                } else if (event == XmlPullParser.TEXT) {
                    if (inText) {
                        sb.append(p.getText());
                    }
                } else if (event == XmlPullParser.END_TAG) {
                    if (isTag(p, "t")) {
                        inText = false;
                    } else if (isTag(p, "tc")) {
                        if (cellStart >= 0 && sb.length() > cellStart) {
                            sb.append(" | ");
                        }
                        cellStart = -1;
                    } else if (isTag(p, "p")) {
                        if (paraStart >= 0 && sb.length() > paraStart) {
                            sb.append('\n');
                        }
                        paraStart = -1;
                    } else if (isTag(p, "tr")) {
                        sb.append('\n');
                    }
                }
                event = p.next();
            }
        }
        return tidy(sb);
    }

    /** 共享字符串 + 每个工作表的单元格文本。 */
    private static String readXlsx(ZipFile zip) throws Exception {
        List<String> shared = new ArrayList<>();
        ZipEntry ss = zip.getEntry("xl/sharedStrings.xml");
        if (ss != null) {
            try (InputStream in = zip.getInputStream(ss)) {
                XmlPullParser p = newParser(in);
                StringBuilder cur = new StringBuilder();
                boolean inSi = false;
                boolean inT = false;
                int event = p.getEventType();
                while (event != XmlPullParser.END_DOCUMENT && shared.size() < 100_000) {
                    if (event == XmlPullParser.START_TAG) {
                        if (isTag(p, "si")) {
                            inSi = true;
                            cur.setLength(0);
                        } else if (inSi && isTag(p, "t")) {
                            inT = true;
                        }
                    } else if (event == XmlPullParser.TEXT) {
                        if (inT) {
                            cur.append(p.getText());
                        }
                    } else if (event == XmlPullParser.END_TAG) {
                        if (isTag(p, "t")) {
                            inT = false;
                        } else if (isTag(p, "si")) {
                            shared.add(cur.toString());
                            inSi = false;
                        }
                    }
                    event = p.next();
                }
            }
        }

        List<ZipEntry> sheets = new ArrayList<>();
        Enumeration<? extends ZipEntry> all = zip.entries();
        while (all.hasMoreElements()) {
            ZipEntry e = all.nextElement();
            String n = e.getName();
            if (n.startsWith("xl/worksheets/sheet") && n.endsWith(".xml")) {
                sheets.add(e);
            }
        }
        Collections.sort(sheets, new Comparator<ZipEntry>() {
            @Override
            public int compare(ZipEntry a, ZipEntry b) {
                return a.getName().compareTo(b.getName());
            }
        });

        StringBuilder sb = new StringBuilder();
        int sheetNo = 0;
        for (ZipEntry sheet : sheets) {
            if (++sheetNo > MAX_SHEETS || sb.length() >= MAX_CHARS) {
                break;
            }
            sb.append("—— 工作表 ").append(sheetNo).append(" ——\n");
            try (InputStream in = zip.getInputStream(sheet)) {
                XmlPullParser p = newParser(in);
                boolean inValue = false;
                boolean inInline = false;
                String type = null;
                StringBuilder cell = new StringBuilder();
                int event = p.getEventType();
                while (event != XmlPullParser.END_DOCUMENT && sb.length() < MAX_CHARS) {
                    if (event == XmlPullParser.START_TAG) {
                        if (isTag(p, "c")) {
                            type = p.getAttributeValue(null, "t");
                            cell.setLength(0);
                        } else if (isTag(p, "v")) {
                            inValue = true;
                        } else if (isTag(p, "is")) {
                            inInline = true;
                        } else if (inInline && isTag(p, "t")) {
                            inValue = true;
                        }
                    } else if (event == XmlPullParser.TEXT) {
                        if (inValue) {
                            cell.append(p.getText());
                        }
                    } else if (event == XmlPullParser.END_TAG) {
                        if (isTag(p, "v") || isTag(p, "t")) {
                            inValue = false;
                        } else if (isTag(p, "is")) {
                            inInline = false;
                        } else if (isTag(p, "c")) {
                            String value = cell.toString();
                            if ("s".equals(type)) {
                                try {
                                    int index = Integer.parseInt(value);
                                    value = index >= 0 && index < shared.size()
                                            ? shared.get(index) : "";
                                } catch (NumberFormatException ignored) {
                                    value = "";
                                }
                            }
                            if (!value.isEmpty()) {
                                sb.append(value).append(" | ");
                            }
                        } else if (isTag(p, "row")) {
                            sb.append('\n');
                        }
                    }
                    event = p.next();
                }
            }
        }
        return tidy(sb);
    }

    /** 每页幻灯片文本。 */
    private static String readPptx(ZipFile zip) throws Exception {
        List<ZipEntry> slides = new ArrayList<>();
        Enumeration<? extends ZipEntry> all = zip.entries();
        while (all.hasMoreElements()) {
            ZipEntry e = all.nextElement();
            String n = e.getName();
            if (n.matches("ppt/slides/slide\\d+\\.xml")) {
                slides.add(e);
            }
        }
        Collections.sort(slides, new Comparator<ZipEntry>() {
            @Override
            public int compare(ZipEntry a, ZipEntry b) {
                return number(a.getName()) - number(b.getName());
            }
        });

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < slides.size() && i < MAX_SLIDES && sb.length() < MAX_CHARS; i++) {
            sb.append("—— 第 ").append(i + 1).append(" 页 ——\n");
            try (InputStream in = zip.getInputStream(slides.get(i))) {
                XmlPullParser p = newParser(in);
                boolean inText = false;
                int event = p.getEventType();
                while (event != XmlPullParser.END_DOCUMENT && sb.length() < MAX_CHARS) {
                    if (event == XmlPullParser.START_TAG) {
                        if (isTag(p, "t")) {
                            inText = true;
                        }
                    } else if (event == XmlPullParser.TEXT) {
                        if (inText) {
                            sb.append(p.getText());
                        }
                    } else if (event == XmlPullParser.END_TAG) {
                        if (isTag(p, "t")) {
                            inText = false;
                        } else if (isTag(p, "p")) {
                            sb.append('\n');
                        }
                    }
                    event = p.next();
                }
            }
        }
        return tidy(sb);
    }

    private static int number(String name) {
        String s = name.substring(name.lastIndexOf('/') + 1);
        s = s.replaceAll("[^0-9]", "");
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
