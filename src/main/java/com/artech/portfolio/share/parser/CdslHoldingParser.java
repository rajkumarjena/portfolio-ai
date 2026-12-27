package com.artech.portfolio.share.parser;

import com.sun.jna.Pointer;
import net.sourceforge.tess4j.ITessAPI;
import net.sourceforge.tess4j.TessAPI;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * SHARE_V1 B: reads a CDSL Transaction Cum Holding Statement PDF.
 *
 * <p>The sample CDSL report is an image-only PDF (no text layer), so each page
 * is rendered to a bitmap. The table grid lines are found from the pixels,
 * every row band is cut into cells, and the cells are read with Tesseract
 * (Tess4J). Only the "STATEMENT OF HOLDINGS" rows of the requested DP ID and
 * Client ID are returned: a holdings row is a grid row whose first cell is an
 * ISIN. Transaction rows have the posted date in the first cell, so they are
 * never picked up.</p>
 *
 * <p>The DP ID and Client ID are used only to filter pages in memory. This
 * class never stores, caches or logs them, and the PDF bytes are not written
 * to disk.</p>
 */
@Component
public class CdslHoldingParser {

    private static final Logger log = LoggerFactory.getLogger(CdslHoldingParser.class);

    private static final float DPI = 300f;
    private static final int DARK = 110;

    private static final Pattern DP_CLIENT = Pattern.compile(
            "DP\\s*[I1lL]D\\s*[:\\-]?\\s*([A-Za-z0-9]+)[^A-Za-z0-9]*"
                    + "Client\\s*[I1lL]D\\s*[:\\-]?\\s*([A-Za-z0-9]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER = Pattern.compile("\\d[\\d,]*(?:\\.\\d+)?");
    private static final Pattern ISIN_VALID = Pattern.compile("^[A-Z]{2}[A-Z0-9]{9}[0-9]$");

    /** OCR confusion pairs for the ISIN cell (each pair maps both ways). */
    private static final char[][] CONFUSIONS = {
            {'O', '0'}, {'I', '1'}, {'L', '1'}, {'S', '5'}, {'B', '8'},
            {'Z', '2'}, {'G', '6'}, {'Q', '0'}, {'D', '0'}, {'T', '7'}, {'A', '4'}
    };
    private static final Map<Character, String> ALTERNATIVES = alternatives();

    /**
     * Reads the holdings of the requested DP ID and Client ID. The result is in
     * report order and has one row per ISIN.
     */
    private static volatile boolean nativeLibsLoaded = false;
    private static volatile String nativeLoadError = null;

    /**
     * Tess4J 5.13.0 ships only libtesseract and relies on libleptonica being
     * present on the machine. On a clean Windows install it is not, so the
     * native load fails with "OCR reader is not available". We bundle both
     * DLLs as classpath resources and load them explicitly (dependency first)
     * before Tess4J touches the engine.
     */
    private static void loadNativeLibs() {
        if (nativeLibsLoaded) {
            return;
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String systemPaths = "/usr/lib64:/usr/lib:/usr/local/lib:/usr/lib/x86_64-linux-gnu";
        if (os.contains("linux")) {
            String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
            String dir = arch.contains("64") ? "linux-x86-64" : "linux-x86";
            // Prefer a system-installed Tesseract (built against this distro's
            // glibc) over the bundled .so files, which may need a newer glibc.
            // Try common install locations across distros (RHEL/OL and Debian/Ubuntu).
            String[] systemCandidates = {
                    "/usr/lib64/libtesseract.so.4", "/usr/lib64/libtesseract.so",
                    "/usr/lib/x86_64-linux-gnu/libtesseract.so.4",
                    "/usr/lib/x86_64-linux-gnu/libtesseract.so",
                    "/usr/lib/libtesseract.so.4", "/usr/lib/libtesseract.so"};
            boolean systemLoaded = false;
            for (String candidate : systemCandidates) {
                try {
                    if (new java.io.File(candidate).exists()) {
                        System.load(candidate);
                        systemLoaded = true;
                        break;
                    }
                } catch (Throwable t) {
                    nativeLoadError = t.toString();
                }
            }
            if (!systemLoaded) {
                try {
                    System.loadLibrary("tesseract");
                    systemLoaded = true;
                } catch (Throwable t) {
                    nativeLoadError = t.toString();
                    log.warn("OCR: system Tesseract not available: {}", t.toString());
                }
            }
            if (systemLoaded) {
                String existing = System.getProperty("jna.library.path", "");
                if (existing.isEmpty()) {
                    System.setProperty("jna.library.path", systemPaths);
                } else if (!existing.contains(systemPaths)) {
                    System.setProperty("jna.library.path", existing + ":" + systemPaths);
                }
                nativeLibsLoaded = true;
                nativeLoadError = null;
                log.info("OCR: using system Tesseract library");
                return;
            }
            // Fall back to the bundled libraries (may fail on older glibc).
            String[] libs = {"liblept.so.5", "libtesseract.so.4"};
            Path tmp = null;
            try {
                tmp = Files.createTempDirectory("share-native-");
                for (String lib : libs) {
                    try (InputStream in = CdslHoldingParser.class
                            .getResourceAsStream("/" + dir + "/" + lib)) {
                        if (in == null) {
                            continue;
                        }
                        Path out = tmp.resolve(lib);
                        Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                        System.load(out.toAbsolutePath().toString());
                    }
                }
                for (String[] pair : new String[][] {
                        {"liblept.so.5", "liblept.so"},
                        {"libtesseract.so.4", "libtesseract.so"}}) {
                    Path src = tmp.resolve(pair[0]);
                    if (Files.exists(src)) {
                        Files.copy(src, tmp.resolve(pair[1]),
                                StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                String existing = System.getProperty("jna.library.path", "");
                String tmpPath = tmp.toAbsolutePath().toString();
                String combined = existing.isEmpty() ? tmpPath : tmpPath + ":" + existing;
                if (!combined.contains(systemPaths)) {
                    combined = combined + ":" + systemPaths;
                }
                System.setProperty("jna.library.path", combined);
                nativeLibsLoaded = true;
                nativeLoadError = null;
                log.info("OCR: bundled Linux libraries loaded from {}", tmpPath);
                return;
            } catch (Throwable t) {
                nativeLoadError = t.toString();
                log.warn("OCR: bundled Linux libraries failed to load: {}", t.toString());
                if (tmp != null) {
                    deleteDir(tmp);
                }
            }
            // Ensure JNA can still find a system install even after bundled failure.
            String existing = System.getProperty("jna.library.path", "");
            if (existing.isEmpty()) {
                System.setProperty("jna.library.path", systemPaths);
            } else if (!existing.contains(systemPaths)) {
                System.setProperty("jna.library.path", existing + ":" + systemPaths);
            }
            nativeLibsLoaded = true;
            return;
        }
        if (!os.contains("win")) {
            // Other OS: leave loading to Tess4J / the JVM.
            nativeLibsLoaded = true;
            return;
        }
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        String dir = arch.contains("64") ? "win32-x86-64" : "win32-x86";
        String[] libs = {"libleptonica1841.dll", "libtesseract541.dll"};
        Path tmp = null;
        try {
            tmp = Files.createTempDirectory("share-native-");
            for (String lib : libs) {
                try (InputStream in = CdslHoldingParser.class
                        .getResourceAsStream("/" + dir + "/" + lib)) {
                    if (in == null) {
                        continue;
                    }
                    Path out = tmp.resolve(lib);
                    Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                    System.load(out.toAbsolutePath().toString());
                }
            }
            nativeLibsLoaded = true;
            nativeLoadError = null;
            log.info("OCR: bundled Windows libraries loaded from {}", tmp.toAbsolutePath());
        } catch (Throwable t) {
            nativeLoadError = t.toString();
            log.warn("OCR: bundled Windows libraries failed to load: {}", t.toString());
            if (tmp != null) {
                deleteDir(tmp);
            }
            nativeLibsLoaded = true;
        }
    }

    public synchronized List<ParsedHolding> parse(byte[] pdfBytes, String dpId, String clientId) {
        loadNativeLibs();
        String wantDp = normalizeId(dpId);
        String wantClient = normalizeId(clientId);
        if (wantDp.isEmpty() || wantClient.isEmpty()) {
            throw new IllegalArgumentException("DP ID and Client ID are required to read the CDSL report");
        }
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new IllegalArgumentException("Select the CDSL report PDF to import");
        }
        Path dataDir = null;
        try {
            dataDir = extractTrainedData();
            return readPages(pdfBytes, wantDp, wantClient, dataDir);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (IOException e) {
            throw new IllegalArgumentException("Unable to read the CDSL report PDF. Select the CDSL holding statement PDF.");
        } catch (Throwable e) {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            String reason = e.toString();
            if (nativeLoadError != null && !nativeLoadError.equals(reason)) {
                reason = reason + " [native load: " + nativeLoadError + "]";
            }
            String hint = os.contains("linux")
                    ? " Install Tesseract on the server (Ubuntu/Debian: "
                            + "sudo apt-get install -y tesseract-ocr tesseract-ocr-eng ; "
                            + "Oracle Linux 8: sudo dnf install tesseract ; "
                            + "Oracle Linux 9: sudo dnf install tesseract tesseract-langpack-eng) "
                            + "and restart the app."
                    : " Install Tesseract on this machine and restart the app.";
            log.error("OCR reader unavailable: {}", reason, e);
            throw new IllegalArgumentException(
                    "The OCR reader is not available on this server. Reason: " + reason + "." + hint);
        } finally {
            deleteDir(dataDir);
        }
    }

    private List<ParsedHolding> readPages(byte[] pdfBytes, String wantDp, String wantClient,
                                          Path dataDir) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdfBytes);
             Ocr ocr = new Ocr(dataDir)) {
            PDFRenderer renderer = new PDFRenderer(document);
            Map<String, ParsedHolding> holdings = new LinkedHashMap<>();
            String currentDp = null;
            String currentClient = null;
            for (int pageIndex = 0; pageIndex < document.getNumberOfPages(); pageIndex++) {
                Page page = Page.of(renderer.renderImageWithDPI(pageIndex, DPI));
                // Account header (present on the first page of every DP / Client
                // section). Continuation pages keep the previous account.
                int headerHeight = Math.max(1, (int) (page.height * 0.30));
                String headerText = ocr.text(ocr.desc, page.crop(0, 0, page.width, headerHeight, 1));
                Matcher matcher = DP_CLIENT.matcher(headerText);
                if (matcher.find()) {
                    currentDp = normalizeId(matcher.group(1));
                    currentClient = normalizeId(matcher.group(2));
                }
                if (currentDp == null || !currentDp.equals(wantDp)
                        || !currentClient.equals(wantClient)) {
                    continue;
                }
                readHoldingRows(page, ocr, holdings);
            }
            if (holdings.isEmpty()) {
                // SHARE_V2 B: the page adds the file name to this message.
                throw new IllegalArgumentException(
                        "No data found for the given DP ID or Client ID in import file");
            }
            return new ArrayList<>(holdings.values());
        }
    }

    private void readHoldingRows(Page page, Ocr ocr, Map<String, ParsedHolding> holdings) {
        List<Integer> lines = page.horizontalLines();
        for (int i = 0; i + 1 < lines.size(); i++) {
            int top = lines.get(i);
            int bottom = lines.get(i + 1);
            int height = bottom - top;
            if (height < 24) {
                continue;
            }
            List<Integer> verticals = page.verticalLines(top, bottom);
            if (verticals.size() < 6) {
                continue; // merged banner / heading row, not a 6-column data row
            }
            int isinInsetX = inset(verticals.get(1) - verticals.get(0), 8, 4);
            int isinInsetY = inset(height, 6, 3);
            String rawIsin = cleanCell(ocr.text(ocr.isin, page.crop(
                    verticals.get(0) + isinInsetX, top + isinInsetY,
                    verticals.get(1) - verticals.get(0) - 2 * isinInsetX,
                    height - 2 * isinInsetY, 2)));
            if (!looksLikeIsin(rawIsin)) {
                continue;
            }
            String isin = correctIsin(rawIsin);
            if (isin == null) {
                isin = rawIsin;
            }
            if (isin.length() > 12) {
                isin = isin.substring(0, 12);
            }
            if (holdings.containsKey(isin)) {
                continue;
            }
            String description = readDescription(page, ocr, verticals, top, height);
            BigDecimal currentBalance = readNumber(page, ocr, verticals, top, height, 2);
            BigDecimal pledgeBalance = readNumber(page, ocr, verticals, top, height, 3);
            BigDecimal closingPrice = readNumber(page, ocr, verticals, top, height, 4);
            holdings.put(isin, new ParsedHolding(isin, description,
                    currentBalance, pledgeBalance, closingPrice));
        }
    }

    private String readDescription(Page page, Ocr ocr, List<Integer> verticals,
                                   int top, int height) {
        int left = verticals.get(1);
        int right = verticals.get(2);
        int insetX = inset(right - left, 10, 4);
        int insetY = inset(height, 6, 3);
        String text = ocr.text(ocr.desc, page.crop(left + insetX, top + insetY,
                right - left - 2 * insetX, height - 2 * insetY, 2));
        String cleaned = text.replace('\f', ' ').replace('\n', ' ').replace('\r', ' ')
                .replaceAll("\\s+", " ").trim();
        cleaned = cleaned.replaceAll("(?i)#HNEW", "#NEW")
                .replaceAll("(?i)SUB-\\s+DIVISION", "SUB-DIVISION")
                .replaceAll("[^A-Za-z0-9 #&.,()/\\-:']", " ")
                .replaceAll("\\s+", " ").trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private BigDecimal readNumber(Page page, Ocr ocr, List<Integer> verticals,
                                  int top, int height, int column) {
        if (column + 1 >= verticals.size()) {
            return null;
        }
        int left = verticals.get(column);
        int right = verticals.get(column + 1);
        if (right - left < 12) {
            return null;
        }
        int insetX = inset(right - left, 8, 4);
        int insetY = inset(height, 6, 3);
        String text = ocr.text(ocr.num, page.crop(left + insetX, top + insetY,
                right - left - 2 * insetX, height - 2 * insetY, 2));
        return firstNumber(text);
    }

    private static BigDecimal firstNumber(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = NUMBER.matcher(text.replace('\f', ' ').replace('\n', ' '));
        if (!matcher.find()) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(matcher.group().replace(",", ""));
            return value.signum() < 0 ? null : value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** True when the cell can be an ISIN with possible OCR noise. */
    private static boolean looksLikeIsin(String text) {
        if (text == null || text.length() < 10 || text.length() > 14 || !text.startsWith("IN")) {
            return false;
        }
        int digits = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 'A' || c > 'Z') {
                if (c < '0' || c > '9') {
                    return false;
                }
                digits++;
            }
        }
        return digits >= 5;
    }

    private static String cleanCell(String text) {
        if (text == null) {
            return "";
        }
        return text.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    static boolean isValidIsin(String isin) {
        if (isin == null || !isin.startsWith("IN") || !ISIN_VALID.matcher(isin).matches()) {
            return false;
        }
        // ISIN check digit: expand letters to two digits, then the Luhn sum.
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < isin.length(); i++) {
            char c = isin.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            } else {
                digits.append(c - 'A' + 10);
            }
        }
        int sum = 0;
        boolean doubleIt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (doubleIt) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            doubleIt = !doubleIt;
        }
        return sum % 10 == 0;
    }

    /**
     * Fixes common OCR slips in an ISIN (0/O, 1/I, 5/S, ...) by trying small
     * changes and keeping the first result whose ISIN check digit is valid.
     */
    static String correctIsin(String raw) {
        if (raw == null) {
            return null;
        }
        String s = cleanCell(raw);
        if (isValidIsin(s)) {
            return s;
        }
        // single character substitution
        for (int i = 0; i < s.length(); i++) {
            String alts = ALTERNATIVES.get(s.charAt(i));
            if (alts == null) {
                continue;
            }
            for (int k = 0; k < alts.length(); k++) {
                String candidate = s.substring(0, i) + alts.charAt(k) + s.substring(i + 1);
                if (isValidIsin(candidate)) {
                    return candidate;
                }
            }
        }
        // one extra character read by OCR (from the right: the tail is usually reliable)
        if (s.length() == 13) {
            for (int i = s.length() - 1; i >= 0; i--) {
                String candidate = s.substring(0, i) + s.substring(i + 1);
                if (isValidIsin(candidate)) {
                    return candidate;
                }
            }
        }
        // one missing character (try the usual OCR look-alikes and digits)
        if (s.length() == 11) {
            String alphabet = "E0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
            for (int i = 0; i <= s.length(); i++) {
                for (int k = 0; k < alphabet.length(); k++) {
                    String candidate = s.substring(0, i) + alphabet.charAt(k) + s.substring(i);
                    if (isValidIsin(candidate)) {
                        return candidate;
                    }
                }
            }
        }
        // two character substitutions
        for (int i = 0; i < s.length(); i++) {
            String altsI = ALTERNATIVES.get(s.charAt(i));
            if (altsI == null) {
                continue;
            }
            for (int j = i + 1; j < s.length(); j++) {
                String altsJ = ALTERNATIVES.get(s.charAt(j));
                if (altsJ == null) {
                    continue;
                }
                for (int a = 0; a < altsI.length(); a++) {
                    for (int b = 0; b < altsJ.length(); b++) {
                        String candidate = s.substring(0, i) + altsI.charAt(a)
                                + s.substring(i + 1, j) + altsJ.charAt(b)
                                + s.substring(j + 1);
                        if (isValidIsin(candidate)) {
                            return candidate;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static Map<Character, String> alternatives() {
        Map<Character, StringBuilder> map = new LinkedHashMap<>();
        for (char[] pair : CONFUSIONS) {
            map.computeIfAbsent(pair[0], k -> new StringBuilder()).append(pair[1]);
            map.computeIfAbsent(pair[1], k -> new StringBuilder()).append(pair[0]);
        }
        Map<Character, String> out = new LinkedHashMap<>();
        map.forEach((k, v) -> out.put(k, v.toString()));
        return out;
    }

    private static String normalizeId(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        int start = 0;
        while (start < cleaned.length() - 1 && cleaned.charAt(start) == '0') {
            start++;
        }
        return cleaned.substring(start);
    }

    private static int inset(int dimension, int max, int min) {
        return Math.max(min, Math.min(max, dimension / 10));
    }

    // ------------------------------------------------------------ OCR -------

    private Path extractTrainedData() {
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream("tessdata/eng.traineddata")) {
            if (in == null) {
                throw new IllegalStateException("OCR language data is missing");
            }
            Path dir = Files.createTempDirectory("share-ocr-");
            Files.copy(in, dir.resolve("eng.traineddata"), StandardCopyOption.REPLACE_EXISTING);
            return dir;
        } catch (IOException e) {
            throw new IllegalStateException("Could not prepare the OCR reader", e);
        }
    }

    private static void deleteDir(Path dir) {
        if (dir == null) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException ignored) {
            // temp cleanup must never fail the import
        }
    }

    /** Thin wrapper over the Tesseract C API with one engine per character set. */
    private static final class Ocr implements AutoCloseable {
        private final TessAPI api = TessAPI.INSTANCE;
        private final ITessAPI.TessBaseAPI isin;
        private final ITessAPI.TessBaseAPI desc;
        private final ITessAPI.TessBaseAPI num;

        Ocr(Path dataDir) {
            String data = dataDir.toAbsolutePath().toString();
            isin = create(data, "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789", 6);
            desc = create(data, null, 6);
            num = create(data, "0123456789.,-", 6);
        }

        private ITessAPI.TessBaseAPI create(String data, String whitelist, int psm) {
            ITessAPI.TessBaseAPI handle = api.TessBaseAPICreate();
            int rc = api.TessBaseAPIInit3(handle, data, "eng");
            if (rc != 0) {
                throw new IllegalStateException("OCR engine could not start");
            }
            // 6 = one uniform block of text, right for a table cell
            api.TessBaseAPISetPageSegMode(handle, psm);
            if (whitelist != null) {
                api.TessBaseAPISetVariable(handle, "tessedit_char_whitelist", whitelist);
            }
            return handle;
        }

        String text(ITessAPI.TessBaseAPI handle, BufferedImage image) {
            int w = image.getWidth();
            int h = image.getHeight();
            byte[] pixels = new byte[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    pixels[y * w + x] = (byte) (image.getRGB(x, y) & 255);
                }
            }
            api.TessBaseAPISetImage(handle, ByteBuffer.wrap(pixels), w, h, 1, w);
            Pointer pointer = api.TessBaseAPIGetUTF8Text(handle);
            if (pointer == null) {
                return "";
            }
            String text = pointer.getString(0, "UTF-8");
            api.TessDeleteText(pointer);
            return text;
        }

        @Override
        public void close() {
            for (ITessAPI.TessBaseAPI handle : new ITessAPI.TessBaseAPI[]{isin, desc, num}) {
                if (handle != null) {
                    api.TessBaseAPIEnd(handle);
                    api.TessBaseAPIDelete(handle);
                }
            }
        }
    }

    /** Grayscale bitmap of one rendered page plus grid line detection. */
    private static final class Page {
        final int width;
        final int height;
        final int[] gray;
        final BufferedImage image;

        private Page(int width, int height, int[] gray, BufferedImage image) {
            this.width = width;
            this.height = height;
            this.gray = gray;
            this.image = image;
        }

        static Page of(BufferedImage rgb) {
            int w = rgb.getWidth();
            int h = rgb.getHeight();
            int[] gray = new int[w * h];
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int pixel = rgb.getRGB(x, y);
                    int value = (((pixel >> 16) & 255) * 299 + ((pixel >> 8) & 255) * 587
                            + (pixel & 255) * 114) / 1000;
                    gray[y * w + x] = value;
                    out.setRGB(x, y, value << 16 | value << 8 | value);
                }
            }
            return new Page(w, h, gray, out);
        }

        BufferedImage crop(int x, int y, int w, int h, int scale) {
            int cx = Math.max(0, Math.min(width - 1, x));
            int cy = Math.max(0, Math.min(height - 1, y));
            int cw = Math.max(1, Math.min(w, width - cx));
            int ch = Math.max(1, Math.min(h, height - cy));
            BufferedImage target = new BufferedImage(cw * scale, ch * scale,
                    BufferedImage.TYPE_BYTE_GRAY);
            Graphics2D g = target.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(image, 0, 0, cw * scale, ch * scale, cx, cy, cx + cw, cy + ch, null);
            g.dispose();
            return target;
        }

        /** Y positions of the long dark horizontal table lines. */
        List<Integer> horizontalLines() {
            List<Integer> raw = new ArrayList<>();
            for (int y = 0; y < height; y++) {
                int minX = Integer.MAX_VALUE;
                int maxX = -1;
                int dark = 0;
                int row = y * width;
                for (int x = 0; x < width; x++) {
                    if (gray[row + x] < DARK) {
                        dark++;
                        if (x < minX) {
                            minX = x;
                        }
                        if (x > maxX) {
                            maxX = x;
                        }
                    }
                }
                int span = maxX - minX;
                if (span > width * 0.45 && dark > span * 0.6) {
                    raw.add(y);
                }
            }
            return merge(raw, 3);
        }

        /** X positions of the vertical table lines that run through this row band. */
        List<Integer> verticalLines(int top, int bottom) {
            int y0 = top + 2;
            int y1 = bottom - 2;
            int span = y1 - y0 + 1;
            if (span < 5) {
                return List.of();
            }
            double needed = span * 0.75;
            List<Integer> raw = new ArrayList<>();
            for (int x = 0; x < width; x++) {
                int dark = 0;
                for (int y = y0; y <= y1; y++) {
                    if (gray[y * width + x] < DARK) {
                        dark++;
                    }
                }
                if (dark >= needed) {
                    raw.add(x);
                }
            }
            return merge(raw, 3);
        }

        private static List<Integer> merge(List<Integer> values, int gap) {
            List<Integer> out = new ArrayList<>();
            int last = -100;
            for (int value : values) {
                if (value - last > gap) {
                    out.add(value);
                }
                last = value;
            }
            return out;
        }
    }
}
