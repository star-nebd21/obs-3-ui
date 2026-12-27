// SPDX-License-Identifier: GPL-2.0-or-later
package org.obsandroid.port;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;
import android.util.Xml;
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

/**
 * Offline multi-version Bible store for OBS Android.
 * Ships with built-in Reina-Valera 1909 (assets/bible/rv1909.tsv) and allows importing
 * additional open/unencrypted Bible translations (RVR1960, NVI, NTV, LBLA, DHH, KJV, NIV, etc.) from:
 *   - OpenSong XML (.xmm/.xml/.bib), Zefania XML, OSIS XML (container & sID/eID milestones),
 *     Beblia/BibleXML, VerseVIEW/EasySlides/Quelea XML, USFX XML
 *   - USFM / SFM (.usfm/.sfm, single file or multi-book .zip archive)
 *   - TheWord (.ont/.nt/.ot/.ontx/.ntx/.otx)
 *   - SQLite: MyBible (.sqlite/.sqlite3/.mybible), MySword (.bbl.mybible), e-Sword (.bblx/.bbli),
 *     OpenLP (.sqlite with book+verse tables), and generic SQLite Bible databases
 *   - JSON: FreeShow (.fsb/.json), VideoPsalm (.vpc/.json), book-array, verse-array, nested object
 *   - Delimited text: TSV, CSV (comma or semicolon), pipe-delimited, or "Book ch:v text" (.tsv/.csv/.txt/.bib)
 *   - Archives: .zip, .vpc, .gz (auto-detected by magic bytes)
 * Imported Bibles are normalized once into canonical TSV files under files/obs-studio/bibles/.
 */
public final class BibleDatabase {
    private static final String TAG = "ObsBible";
    public static final String BUILTIN_ID = "rv1909";
    private static final long MAX_IMPORT_BYTES = 64L * 1024L * 1024L;
    private static final int OT_VERSE_COUNT = 23145;
    private static final int NT_VERSE_COUNT = 7957;
    private static final int FULL_VERSE_COUNT = OT_VERSE_COUNT + NT_VERSE_COUNT;

    public static final int BOOK_COUNT = 73;
    public static final String[] BOOK_NAMES = {
        "Genesis", "Exodus", "Leviticus", "Numbers", "Deuteronomy", "Joshua", "Judges", "Ruth",
        "1 Samuel", "2 Samuel", "1 Kings", "2 Kings", "1 Chronicles", "2 Chronicles", "Ezra", "Nehemiah", "Esther",
        "Job", "Psalms", "Proverbs", "Ecclesiastes", "Song of Songs", "Isaiah", "Jeremiah", "Lamentations", "Ezekiel", "Daniel",
        "Hosea", "Joel", "Amos", "Obadiah", "Jonah", "Micah", "Nahum", "Habakkuk", "Zephaniah", "Haggai", "Zechariah", "Malachi",
        "Matthew", "Mark", "Luke", "John", "Acts", "Romans", "1 Corinthians", "2 Corinthians", "Galatians", "Ephesians",
        "Philippians", "Colossians", "1 Thessalonians", "2 Thessalonians", "1 Timothy", "2 Timothy", "Titus", "Philemon",
        "Hebrews", "James", "1 Peter", "2 Peter", "1 John", "2 John", "3 John", "Jude", "Revelation",
        // Deuterocanonical books (indices 66..72, preserving 0..65 compatibility)
        "Tobit", "Judith", "1 Maccabees", "2 Maccabees", "Wisdom", "Sirach", "Baruch"
    };

    private static final Map<Integer, Integer> MYBIBLE_BOOK_MAP = new HashMap<>();
    private static final Map<String, Integer> BOOK_ALIAS_MAP = new HashMap<>();
    private static final Pattern P_RF = Pattern.compile("(?is)<rf[^>]*>.*?</rf>|<RF>.*?<Rf>");
    private static final Pattern P_TS = Pattern.compile("(?is)<ts[^>]*>.*?</ts>|<TS\\d*>.*?<Ts>");
    private static final Pattern P_F = Pattern.compile("(?is)<f[^>]*>.*?</f>");
    private static final Pattern P_WHGT = Pattern.compile("<W[HGT][^>]*>");
    private static final Pattern P_TAGS = Pattern.compile("<[^>]+>");
    private static final Pattern P_BRACES = Pattern.compile("\\{[^{}]*\\}");
    private static final Pattern P_MULTI_SPACE = Pattern.compile("\\s{2,}");
    private static final Pattern P_DIACRITICS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern P_NON_DIGIT = Pattern.compile("[^0-9]");

    static {
        int[] myBibleNums = {
            10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150, 160, 190,
            220, 230, 240, 250, 260, 290, 300, 310, 330, 340, 350, 360, 370, 380, 390,
            400, 410, 420, 430, 440, 450, 460,
            470, 480, 490, 500, 510, 520, 530, 540, 550, 560, 570, 580, 590, 600, 610,
            620, 630, 640, 650, 660, 670, 680, 690, 700, 710, 720, 730
        };
        for (int i = 0; i < myBibleNums.length; ++i) {
            MYBIBLE_BOOK_MAP.put(myBibleNums[i], i);
        }
        // Standard MyBible deuterocanonical book numbers -> indices 66..72
        MYBIBLE_BOOK_MAP.put(170, 66); // Tobit
        MYBIBLE_BOOK_MAP.put(180, 67); // Judith
        MYBIBLE_BOOK_MAP.put(200, 68); // 1 Maccabees
        MYBIBLE_BOOK_MAP.put(462, 68);
        MYBIBLE_BOOK_MAP.put(210, 69); // 2 Maccabees
        MYBIBLE_BOOK_MAP.put(464, 69);
        MYBIBLE_BOOK_MAP.put(270, 70); // Wisdom
        MYBIBLE_BOOK_MAP.put(280, 71); // Sirach / Ecclesiasticus
        MYBIBLE_BOOK_MAP.put(320, 72); // Baruch

        String[][] aliases = {
            {"genesis", "gen", "gn", "ge"},
            {"exodo", "exodus", "exod", "exo", "ex"},
            {"levitico", "leviticus", "lev", "lv", "le"},
            {"numeros", "numbers", "num", "nm", "nu"},
            {"deuteronomio", "deuteronomy", "deut", "deu", "dt"},
            {"josue", "joshua", "josh", "jos"},
            {"jueces", "judges", "juizes", "judg", "jdg", "jue", "jz"},
            {"rut", "ruth", "rth", "ru", "rt"},
            {"1 samuel", "1samuel", "1sam", "1sa", "1sm", "1s", "i samuel", "1 sam", "1o samuel", "1a samuel"},
            {"2 samuel", "2samuel", "2sam", "2sa", "2sm", "2s", "ii samuel", "2 sam", "2o samuel", "2a samuel"},
            {"1 reyes", "1reyes", "1 kings", "1kings", "1 reis", "1reis", "1kgs", "1ki", "1re", "1r", "i reyes", "1 kgs", "1 ki", "1 re"},
            {"2 reyes", "2reyes", "2 kings", "2kings", "2 reis", "2reis", "2kgs", "2ki", "2re", "2r", "ii reyes", "2 kgs", "2 ki", "2 re"},
            {"1 cronicas", "1cronicas", "1 chronicles", "1chronicles", "1chr", "1ch", "1cr", "i cronicas", "1 chr", "1 ch", "1 cr"},
            {"2 cronicas", "2cronicas", "2 chronicles", "2chronicles", "2chr", "2ch", "2cr", "ii cronicas", "2 chr", "2 ch", "2 cr"},
            {"esdras", "ezra", "ezr", "esd"},
            {"nehemias", "nehemiah", "neh", "ne"},
            {"ester", "esther", "esth", "est"},
            {"job", "jo", "jb"},
            {"salmos", "salmo", "psalms", "psalm", "psa", "ps", "sal", "sl"},
            {"proverbios", "proverbs", "prov", "pro", "pr", "pv"},
            {"eclesiastes", "ecclesiastes", "eccl", "ecc", "ec", "ecl"},
            {"cantares", "cantar", "cantar de los cantares", "canticos", "song of solomon", "song of songs", "song", "sng", "sos", "cnt", "ct", "cant"},
            {"isaias", "isaiah", "isa", "is"},
            {"jeremias", "jeremiah", "jer", "jr"},
            {"lamentaciones", "lamentations", "lamentacoes", "lam", "lm"},
            {"ezequiel", "ezekiel", "ezek", "ezk", "ez", "eze"},
            {"daniel", "dan", "dn", "da"},
            {"oseas", "oseias", "hosea", "hos", "os"},
            {"joel", "jol", "jl"},
            {"amos", "amo", "am"},
            {"abdias", "obadias", "obadiah", "obad", "oba", "ob", "abd"},
            {"jonas", "jonah", "jon"},
            {"miqueas", "miqueias", "micah", "mic", "mi", "mq"},
            {"nahum", "naum", "nah", "nam", "na"},
            {"habacuc", "habacuque", "habakkuk", "hab", "hc"},
            {"sofonias", "zephaniah", "zeph", "zep", "sof", "sf"},
            {"hageo", "ageu", "haggai", "hag", "hg", "ag"},
            {"zacarias", "zechariah", "zech", "zec", "zac", "zc"},
            {"malaquias", "malachi", "mal", "ml"},
            {"mateo", "mateus", "matthew", "matt", "mat", "mt"},
            {"marcos", "mark", "mrk", "mar", "mc", "mk"},
            {"lucas", "luke", "luk", "luc", "lc", "lk"},
            {"juan", "joao", "john", "jhn", "jn", "joa"},
            {"hechos", "hechos de los apostoles", "atos", "acts", "act", "hch", "at"},
            {"romanos", "romans", "rom", "rm", "ro"},
            {"1 corintios", "1corintios", "1 corinthians", "1corinthians", "1cor", "1co", "i corintios", "1 cor", "1 co"},
            {"2 corintios", "2corintios", "2 corinthians", "2corinthians", "2cor", "2co", "ii corintios", "2 cor", "2 co"},
            {"galatas", "galatians", "gal", "ga", "gl"},
            {"efesios", "ephesians", "eph", "ef"},
            {"filipenses", "philippians", "phil", "php", "fil", "fp"},
            {"colosenses", "colossenses", "colossians", "col", "cl"},
            {"1 tesalonicenses", "1tesalonicenses", "1 tessalonicenses", "1 thessalonians", "1thessalonians", "1thess", "1th", "1ts", "1tes", "1 thess", "1 th"},
            {"2 tesalonicenses", "2tesalonicenses", "2 tessalonicenses", "2 thessalonians", "2thessalonians", "2thess", "2th", "2ts", "2tes", "2 thess", "2 th"},
            {"1 timoteo", "1timoteo", "1 timothy", "1timothy", "1tim", "1ti", "1tm", "1 tim", "1 ti"},
            {"2 timoteo", "2timoteo", "2 timothy", "2timothy", "2tim", "2ti", "2tm", "2 tim", "2 ti"},
            {"tito", "titus", "tit", "tt"},
            {"filemon", "filemom", "philemon", "phlm", "phm", "flm"},
            {"hebreos", "hebreus", "hebrews", "heb", "hb", "he"},
            {"santiago", "tiago", "james", "jas", "jam", "stg", "tg"},
            {"1 pedro", "1pedro", "1 peter", "1peter", "1pet", "1pe", "1p", "1pd", "1 pet", "1 pe"},
            {"2 pedro", "2pedro", "2 peter", "2peter", "2pet", "2pe", "2p", "2pd", "2 pet", "2 pe"},
            {"1 juan", "1juan", "1 joao", "1joao", "1 john", "1john", "1jn", "1jo", "1jhn", "1 jn"},
            {"2 juan", "2juan", "2 joao", "2joao", "2 john", "2john", "2jn", "2jo", "2jhn", "2 jn"},
            {"3 juan", "3juan", "3 joao", "3joao", "3 john", "3john", "3jn", "3jo", "3jhn", "3 jn"},
            {"judas", "jude", "jud", "jd"},
            {"apocalipsis", "apocalipse", "revelation", "revelations", "rev", "ap", "apoc", "re"},
            {"tobias", "tobit", "tob", "tb"},
            {"judit", "judith", "jdt", "jth"},
            {"1 macabeos", "1macabeos", "1 maccabees", "1maccabees", "1macc", "1ma", "1mac", "i macabeos", "1 mac"},
            {"2 macabeos", "2macabeos", "2 maccabees", "2maccabees", "2macc", "2ma", "2mac", "ii macabeos", "2 mac"},
            {"sabiduria", "sabedoria", "wisdom", "wisdom of solomon", "wis", "sab", "ws"},
            {"eclesiastico", "siracida", "sirac", "ben sira", "sirach", "ecclesiasticus", "sir", "eclo", "ecclus"},
            {"baruc", "baruch", "bar", "ba"}
        };
        for (int i = 0; i < aliases.length; ++i) {
            BOOK_ALIAS_MAP.put(normalize(BOOK_NAMES[i]), i);
            for (String a : aliases[i]) {
                BOOK_ALIAS_MAP.put(normalize(a), i);
                BOOK_ALIAS_MAP.put(normalize(a).replace(" ", ""), i);
            }
        }
    }

    public static final class BibleVersionInfo {
        public final String id;
        public final String name;
        public final String abbr;
        public final int verseCount;
        public final boolean builtin;
        final String fileName;

        BibleVersionInfo(String id, String name, String abbr, int verseCount, boolean builtin, String fileName) {
            this.id = id;
            this.name = name;
            this.abbr = abbr;
            this.verseCount = verseCount;
            this.builtin = builtin;
            this.fileName = fileName;
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("name", name);
                o.put("abbr", abbr);
                o.put("verseCount", verseCount);
                o.put("builtin", builtin);
            } catch (Throwable ignored) {}
            return o;
        }
    }

    public static final class ImportResult {
        public final boolean ok;
        public final String id;
        public final String name;
        public final String abbr;
        public final int verseCount;
        public final String message;

        ImportResult(boolean ok, String id, String name, String abbr, int verseCount, String message) {
            this.ok = ok;
            this.id = id != null ? id : "";
            this.name = name != null ? name : "";
            this.abbr = abbr != null ? abbr : "";
            this.verseCount = verseCount;
            this.message = message != null ? message : "";
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("ok", ok);
                o.put("id", id);
                o.put("name", name);
                o.put("abbr", abbr);
                o.put("verseCount", verseCount);
                o.put("message", message);
            } catch (Throwable ignored) {}
            return o;
        }
    }

    public static final class VerseEntry {
        public final int book;
        public final int chapter;
        public final int verse;
        public final String text;
        final String norm;

        VerseEntry(int book, int chapter, int verse, String text) {
            this.book = book;
            this.chapter = chapter;
            this.verse = verse;
            this.text = text;
            this.norm = normalize(text);
        }

        public String ref() {
            String bn = (book >= 0 && book < BOOK_NAMES.length) ? BOOK_NAMES[book] : "";
            return bn + " " + chapter + ":" + verse;
        }
    }

    private static final class EncryptedBibleException extends IOException {
        EncryptedBibleException(String msg) { super(msg); }
    }

    private static volatile boolean sCatalogLoaded = false;
    private static volatile boolean sLoaded = false;
    private static String sActiveVersionId = BUILTIN_ID;
    private static final Map<String, BibleVersionInfo> sVersions = new LinkedHashMap<>();
    private static final List<VerseEntry> sAll = new ArrayList<>();
    @SuppressWarnings("unchecked")
    private static final List<List<String>>[] sBooks = new List[BOOK_COUNT];
    private static int[][] sCanonicalMap; // [31102][3] -> {book, chapter, verse} for TheWord .ont/.ot/.nt

    private static File biblesDir(Context ctx) {
        File dir = new File(ctx.getFilesDir(), "obs-studio/bibles");
        if (!dir.isDirectory()) dir.mkdirs();
        return dir;
    }

    private static File manifestFile(Context ctx) {
        return new File(biblesDir(ctx), "manifest.json");
    }

    private static synchronized void ensureCatalog(Context ctx) {
        if (ctx == null) return;
        if (sCatalogLoaded) return;
        sCatalogLoaded = true;
        sVersions.clear();
        sVersions.put(BUILTIN_ID, new BibleVersionInfo(
            BUILTIN_ID, "Reina-Valera 1909", "RV1909", 31102, true, ""));
        File mf = manifestFile(ctx);
        if (mf.isFile()) {
            try (FileInputStream fis = new FileInputStream(mf)) {
                byte[] buf = readBounded(fis, 2 * 1024 * 1024);
                JSONArray arr = new JSONArray(new String(buf, StandardCharsets.UTF_8));
                File dir = biblesDir(ctx);
                for (int i = 0; i < arr.length(); ++i) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String id = o.optString("id", "").trim();
                    String file = o.optString("file", "").trim();
                    if (id.isEmpty() || BUILTIN_ID.equals(id) || file.isEmpty()) continue;
                    File tsv = new File(dir, file);
                    if (!tsv.isFile()) continue;
                    String name = o.optString("name", id);
                    String abbr = o.optString("abbr", deriveAbbr(name, id));
                    int count = o.optInt("verseCount", 0);
                    sVersions.put(id, new BibleVersionInfo(id, name, abbr, count, false, file));
                }
            } catch (Throwable t) {
                Log.w(TAG, "Failed reading bible manifest: " + t.getMessage());
            }
        }
    }

    private static synchronized void saveCatalogLocked(Context ctx) {
        if (ctx == null) return;
        File mf = manifestFile(ctx);
        File tmp = new File(mf.getParentFile(), "manifest.json.tmp");
        try {
            JSONArray arr = new JSONArray();
            for (BibleVersionInfo info : sVersions.values()) {
                if (info.builtin) continue;
                JSONObject o = info.toJson();
                o.put("file", info.fileName);
                arr.put(o);
            }
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(arr.toString(2).getBytes(StandardCharsets.UTF_8));
                fos.getFD().sync();
            }
            if (!tmp.renameTo(mf)) {
                try (FileOutputStream fos = new FileOutputStream(mf)) {
                    fos.write(arr.toString(2).getBytes(StandardCharsets.UTF_8));
                }
                tmp.delete();
            }
        } catch (Throwable t) {
            tmp.delete();
            Log.w(TAG, "Failed saving bible manifest: " + t.getMessage());
        }
    }

    public static synchronized List<BibleVersionInfo> listVersions(Context ctx) {
        ensureCatalog(ctx);
        return new ArrayList<>(sVersions.values());
    }

    public static synchronized String getActiveVersionId(Context ctx) {
        ensureCatalog(ctx);
        return sVersions.containsKey(sActiveVersionId) ? sActiveVersionId : BUILTIN_ID;
    }

    public static synchronized BibleVersionInfo getActiveVersion(Context ctx) {
        ensureCatalog(ctx);
        BibleVersionInfo info = sVersions.get(sActiveVersionId);
        return info != null ? info : sVersions.get(BUILTIN_ID);
    }

    public static synchronized boolean setActiveVersion(Context ctx, String versionId) {
        if (ctx == null) return false;
        ensureCatalog(ctx);
        String target = (versionId != null && sVersions.containsKey(versionId)) ? versionId : BUILTIN_ID;
        if (sLoaded && target.equals(sActiveVersionId)) return true;
        sActiveVersionId = target;
        sLoaded = false;
        ensureLoaded(ctx);
        return sLoaded && target.equals(sActiveVersionId);
    }

    public static synchronized boolean deleteVersion(Context ctx, String versionId) {
        if (ctx == null || versionId == null || BUILTIN_ID.equals(versionId)) return false;
        ensureCatalog(ctx);
        BibleVersionInfo removed = sVersions.remove(versionId);
        if (removed == null) return false;
        if (removed.fileName != null && !removed.fileName.isEmpty()) {
            File f = new File(biblesDir(ctx), removed.fileName);
            if (f.isFile()) f.delete();
        }
        saveCatalogLocked(ctx);
        if (versionId.equals(sActiveVersionId)) {
            sActiveVersionId = BUILTIN_ID;
            sLoaded = false;
            ensureLoaded(ctx);
        }
        return true;
    }

    public static synchronized void ensureLoaded(Context ctx) {
        if (sLoaded || ctx == null) return;
        ensureCatalog(ctx);
        BibleVersionInfo active = sVersions.get(sActiveVersionId);
        if (active == null) {
            sActiveVersionId = BUILTIN_ID;
            active = sVersions.get(BUILTIN_ID);
        }
        for (int i = 0; i < BOOK_COUNT; ++i) sBooks[i] = new ArrayList<>();
        sAll.clear();

        InputStream raw = null;
        try {
            if (active != null && !active.builtin && active.fileName != null && !active.fileName.isEmpty()) {
                File custom = new File(biblesDir(ctx), active.fileName);
                if (custom.isFile()) raw = new FileInputStream(custom);
            }
            if (raw == null) {
                sActiveVersionId = BUILTIN_ID;
                raw = ctx.getAssets().open("bible/rv1909.tsv");
            }
            try (BufferedReader br = new BufferedReader(new InputStreamReader(raw, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    int t1 = line.indexOf('\t');
                    if (t1 <= 0) continue;
                    int t2 = line.indexOf('\t', t1 + 1);
                    if (t2 <= t1) continue;
                    int t3 = line.indexOf('\t', t2 + 1);
                    if (t3 <= t2) continue;
                    int b = Integer.parseInt(line.substring(0, t1));
                    int c = Integer.parseInt(line.substring(t1 + 1, t2));
                    int v = Integer.parseInt(line.substring(t2 + 1, t3));
                    String txt = line.substring(t3 + 1);
                    if (b < 0 || b >= BOOK_COUNT || c < 1 || v < 1) continue;
                    while (sBooks[b].size() < c) sBooks[b].add(new ArrayList<>());
                    List<String> ch = sBooks[b].get(c - 1);
                    while (ch.size() < v) ch.add("");
                    ch.set(v - 1, txt);
                    sAll.add(new VerseEntry(b, c, v, txt));
                }
            }
            sLoaded = true;
            Log.i(TAG, "Loaded Bible [" + sActiveVersionId + "]: " + sAll.size() + " verses");
        } catch (Throwable t) {
            Log.e(TAG, "Failed to load Bible [" + sActiveVersionId + "]", t);
            if (!BUILTIN_ID.equals(sActiveVersionId)) {
                sActiveVersionId = BUILTIN_ID;
                sLoaded = false;
                ensureLoaded(ctx);
            }
        }
    }

    private static synchronized int[][] loadCanonicalMap(Context ctx) throws IOException {
        if (sCanonicalMap != null) return sCanonicalMap;
        List<int[]> coords = new ArrayList<>(FULL_VERSE_COUNT);
        try (InputStream is = ctx.getAssets().open("bible/rv1909.tsv");
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                int t1 = line.indexOf('\t');
                if (t1 <= 0) continue;
                int t2 = line.indexOf('\t', t1 + 1);
                if (t2 <= t1) continue;
                int t3 = line.indexOf('\t', t2 + 1);
                if (t3 <= t2) continue;
                int b = Integer.parseInt(line.substring(0, t1));
                int c = Integer.parseInt(line.substring(t1 + 1, t2));
                int v = Integer.parseInt(line.substring(t2 + 1, t3));
                coords.add(new int[]{b, c, v});
            }
        }
        sCanonicalMap = coords.toArray(new int[0][]);
        return sCanonicalMap;
    }

    private static final String SUPPORTED_FORMATS_HELP =
        "Supported formats: XML (OpenSong .xmm, Zefania, OSIS, Beblia, USFX, VerseVIEW/EasySlides), "
        + "SQLite (MyBible, MySword .bbl.mybible, e-Sword .bbli/.bblx, OpenLP), "
        + "JSON (FreeShow .fsb, VideoPsalm .vpc), TheWord (.ont/.nt/.ot), USFM (.usfm/.sfm), "
        + "TSV, CSV, TXT, and .zip/.gz files.";

    public static synchronized ImportResult importBible(Context ctx, String sourcePath, String customName, String customAbbr) {
        if (ctx == null || sourcePath == null || sourcePath.trim().isEmpty()) {
            return new ImportResult(false, "", "", "", 0, "Select a Bible file to import.");
        }
        ensureCatalog(ctx);
        File src = new File(sourcePath.trim());
        if (!src.isFile() || !src.canRead()) {
            return new ImportResult(false, "", "", "", 0, "Cannot read the selected file.");
        }
        if (src.length() <= 0 || src.length() > MAX_IMPORT_BYTES) {
            return new ImportResult(false, "", "", "", 0, "File is empty or too large (max. 64 MB).");
        }

        List<File> tempFiles = new ArrayList<>();
        try {
            String effectiveName = src.getName();
            String lower = effectiveName.toLowerCase(Locale.ROOT);
            byte[] head = readHeadBytes(src, 16);

            boolean isZip = (head.length >= 4 && head[0] == 0x50 && head[1] == 0x4B
                && (head[2] == 0x03 || head[2] == 0x05 || head[2] == 0x07))
                || lower.endsWith(".zip") || lower.endsWith(".vpc");
            boolean isGzip = (head.length >= 2 && (head[0] & 0xFF) == 0x1F && (head[1] & 0xFF) == 0x8B)
                || lower.endsWith(".gz");

            ParsedBible parsed;
            if (isZip) {
                parsed = parseZipArchive(ctx, src, tempFiles);
            } else if (isGzip) {
                File gzOut = decompressGzipToTemp(ctx, src);
                tempFiles.add(gzOut);
                String innerName = lower.endsWith(".gz") ? effectiveName.substring(0, effectiveName.length() - 3) : effectiveName;
                effectiveName = innerName;
                parsed = parseAnyBibleFile(ctx, gzOut, innerName.toLowerCase(Locale.ROOT));
            } else {
                parsed = parseAnyBibleFile(ctx, src, lower);
            }

            if (parsed.verses.size() < 10) {
                return new ImportResult(false, "", "", "", parsed.verses.size(),
                    "Not enough valid verses found (detected: " + parsed.verses.size()
                    + "). " + SUPPORTED_FORMATS_HELP);
            }

            String baseFileName = stripExtension(effectiveName);
            String finalName = (customName != null && !customName.trim().isEmpty())
                ? customName.trim()
                : (!parsed.detectedName.isEmpty() ? parsed.detectedName : prettifyFilename(baseFileName));
            if (finalName.length() > 64) finalName = finalName.substring(0, 64).trim();

            String finalAbbr = (customAbbr != null && !customAbbr.trim().isEmpty())
                ? customAbbr.trim().toUpperCase(Locale.ROOT)
                : (!parsed.detectedAbbr.isEmpty() ? parsed.detectedAbbr.toUpperCase(Locale.ROOT) : deriveAbbr(finalName, baseFileName));
            if (finalAbbr.length() > 14) finalAbbr = finalAbbr.substring(0, 14).trim();

            String id = makeUniqueId(finalAbbr, finalName);
            String tsvName = id + ".tsv";
            File dir = biblesDir(ctx);
            File dst = new File(dir, tsvName);
            File tmp = new File(dir, tsvName + ".tmp");

            List<ParsedVerse> sorted = new ArrayList<>(parsed.verses.values());
            Collections.sort(sorted, (a, b) -> {
                if (a.book != b.book) return Integer.compare(a.book, b.book);
                if (a.chapter != b.chapter) return Integer.compare(a.chapter, b.chapter);
                return Integer.compare(a.verse, b.verse);
            });

            try (BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8))) {
                for (ParsedVerse pv : sorted) {
                    bw.write(Integer.toString(pv.book));
                    bw.write('\t');
                    bw.write(Integer.toString(pv.chapter));
                    bw.write('\t');
                    bw.write(Integer.toString(pv.verse));
                    bw.write('\t');
                    bw.write(pv.text);
                    bw.write('\n');
                }
            }
            if (!tmp.renameTo(dst)) {
                try (FileInputStream in = new FileInputStream(tmp); FileOutputStream out = new FileOutputStream(dst)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                tmp.delete();
            }

            BibleVersionInfo info = new BibleVersionInfo(id, finalName, finalAbbr, sorted.size(), false, tsvName);
            sVersions.put(id, info);
            saveCatalogLocked(ctx);
            sActiveVersionId = id;
            sLoaded = false;
            ensureLoaded(ctx);

            String msg = "Version imported: " + finalName + " (" + finalAbbr + ") · " + sorted.size() + " verses.";
            Log.i(TAG, msg);
            return new ImportResult(true, id, finalName, finalAbbr, sorted.size(), msg);
        } catch (EncryptedBibleException ebe) {
            Log.w(TAG, "Encrypted/proprietary Bible rejected: " + ebe.getMessage());
            return new ImportResult(false, "", "", "", 0, ebe.getMessage());
        } catch (Throwable t) {
            Log.e(TAG, "Bible import failed", t);
            return new ImportResult(false, "", "", "", 0, "Error importing Bible: " + t.getMessage());
        } finally {
            for (File f : tempFiles) {
                try { if (f != null && f.exists()) f.delete(); } catch (Throwable ignored) {}
            }
        }
    }

    private static final class ParsedVerse {
        final int book;
        final int chapter;
        final int verse;
        final String text;
        ParsedVerse(int b, int c, int v, String t) {
            this.book = b; this.chapter = c; this.verse = v; this.text = t;
        }
    }

    private static final class ParsedBible {
        final Map<Long, ParsedVerse> verses = new LinkedHashMap<>();
        String detectedName = "";
        String detectedAbbr = "";

        void add(int book, int chapter, int verse, String rawText) {
            if (book < 0 || book >= BOOK_COUNT || chapter < 1 || chapter > 200 || verse < 1 || verse > 250) return;
            String clean = cleanVerseText(rawText);
            if (clean.isEmpty()) return;
            long key = (((long) book) << 20) | (((long) chapter) << 10) | ((long) verse);
            verses.put(key, new ParsedVerse(book, chapter, verse, clean));
        }

        void mergeFrom(ParsedBible other) {
            if (other == null) return;
            if (this.detectedName.isEmpty() && !other.detectedName.isEmpty()) this.detectedName = other.detectedName;
            if (this.detectedAbbr.isEmpty() && !other.detectedAbbr.isEmpty()) this.detectedAbbr = other.detectedAbbr;
            this.verses.putAll(other.verses);
        }
    }

    private static byte[] readHeadBytes(File file, int count) throws IOException {
        byte[] buf = new byte[count];
        try (FileInputStream fis = new FileInputStream(file)) {
            int n = fis.read(buf);
            if (n <= 0) return new byte[0];
            if (n == count) return buf;
            byte[] exact = new byte[n];
            System.arraycopy(buf, 0, exact, 0, n);
            return exact;
        }
    }

    private static boolean hasUtf16Bom(byte[] data) {
        return data.length >= 2 && (
            ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xFE)
            || ((data[0] & 0xFF) == 0xFE && (data[1] & 0xFF) == 0xFF)
        );
    }

    private static boolean looksLikeEncryptedOrBinary(byte[] sample) {
        if (sample.length < 32 || hasUtf16Bom(sample)) return false;
        int nuls = 0;
        int badCtrl = 0;
        for (byte b : sample) {
            int u = b & 0xFF;
            if (u == 0) nuls++;
            else if (u < 0x09 || (u >= 0x0E && u < 0x20) || u == 0x7F) badCtrl++;
        }
        return nuls >= 4 || (badCtrl * 100 / sample.length) >= 12;
    }

    private static String decodeTextAuto(byte[] bytes) {
        if (bytes.length >= 2) {
            int b0 = bytes[0] & 0xFF, b1 = bytes[1] & 0xFF;
            if (b0 == 0xFF && b1 == 0xFE) {
                return stripBom(new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE));
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return stripBom(new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE));
            }
        }
        try {
            String utf8 = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();
            return stripBom(utf8);
        } catch (CharacterCodingException e) {
            Charset cp1252 = Charset.isSupported("windows-1252")
                ? Charset.forName("windows-1252") : StandardCharsets.ISO_8859_1;
            return stripBom(new String(bytes, cp1252));
        }
    }

    private static String readAllTextAuto(File file) throws IOException {
        byte[] raw;
        try (FileInputStream fis = new FileInputStream(file)) {
            raw = readBounded(fis, MAX_IMPORT_BYTES);
        }
        return decodeTextAuto(raw);
    }

    private static ParsedBible parseAnyBibleFile(Context ctx, File file, String lowerName) throws Exception {
        byte[] sample = readHeadBytes(file, 4096);
        String sampleAscii = new String(sample, 0, Math.min(sample.length, 64), StandardCharsets.ISO_8859_1);

        boolean isSqlite = (sample.length >= 16 && sampleAscii.startsWith("SQLite format 3"))
            || lowerName.endsWith(".sqlite") || lowerName.endsWith(".sqlite3")
            || lowerName.endsWith(".bblx") || lowerName.endsWith(".bbli")
            || lowerName.endsWith(".mybible") || lowerName.endsWith(".db");
        if (isSqlite) {
            if (!(sample.length >= 16 && sampleAscii.startsWith("SQLite format 3"))) {
                throw new EncryptedBibleException(
                    "The selected file is not a valid unencrypted SQLite database. " + SUPPORTED_FORMATS_HELP);
            }
            return parseSqliteBible(file);
        }

        if (looksLikeEncryptedOrBinary(sample)) {
            String ext = getExt(lowerName);
            throw new EncryptedBibleException(
                "This file (" + ext + ") is encrypted or uses a proprietary binary format "
                + "(such as Holyrics .bib/.bip modules or encrypted .ewb files) and cannot be read directly.\n\n"
                + "Download or export your Bible in an open, unencrypted format. " + SUPPORTED_FORMATS_HELP);
        }

        String headText = decodeTextAuto(sample).trim();

        // 1. Explicit TheWord extensions FIRST (line 1 frequently starts with <TS> or [heading])
        if (lowerName.endsWith(".ont") || lowerName.endsWith(".nt") || lowerName.endsWith(".ot")
                || lowerName.endsWith(".ontx") || lowerName.endsWith(".ntx") || lowerName.endsWith(".otx")) {
            return parseTheWordBible(ctx, file, lowerName);
        }

        // 2. Explicit USFM / SFM extensions or markers (\id GEN, \c 1, \v 1 ...)
        if (lowerName.endsWith(".usfm") || lowerName.endsWith(".sfm")
                || headText.startsWith("\\id ") || headText.contains("\n\\id ") || headText.contains("\n\\c ")) {
            return parseUsfmBible(file);
        }

        // 3. XML (OpenSong .xmm, Zefania, OSIS, Beblia, USFX, VerseVIEW, EasySlides, Quelea)
        if (headText.startsWith("<") || lowerName.endsWith(".xml") || lowerName.endsWith(".xmm")
                || lowerName.endsWith(".osis") || lowerName.endsWith(".usfx")) {
            return parseXmlBible(file);
        }

        // 4. JSON (FreeShow .fsb, VideoPsalm .vpc/.json, arrays, nested objects)
        boolean looksJson = headText.startsWith("{")
            || (headText.startsWith("[") && headText.replaceFirst("^\\[\\s*", "").startsWith("{"));
        if (lowerName.endsWith(".json") || lowerName.endsWith(".fsb") || looksJson) {
            try {
                ParsedBible jp = parseJsonBible(file);
                if (jp.verses.size() >= 10) return jp;
            } catch (Throwable jsonErr) {
                if (lowerName.endsWith(".json") || lowerName.endsWith(".fsb")) throw jsonErr;
            }
        }

        // 5. Delimited text (TSV, CSV, semicolon, pipe, or "Book ch:v text"), with fallback to TheWord if exact canonical line count
        ParsedBible parsed = parseDelimitedTextBible(file, lowerName.endsWith(".csv"));
        if (parsed.verses.size() < 10) {
            ParsedBible tw = tryParseTheWordIfCanonical(ctx, file);
            if (tw != null && tw.verses.size() >= 10) return tw;
        }
        return parsed;
    }

    private static ParsedBible parseZipArchive(Context ctx, File zipFile, List<File> tempFiles) throws Exception {
        List<File> extracted = new ArrayList<>();
        List<String> origNames = new ArrayList<>();
        long totalUnpacked = 0;
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(zipFile)))) {
            ZipEntry entry;
            int fileCount = 0;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String name = new File(entry.getName()).getName();
                if (name.startsWith(".") || name.startsWith("__")) continue;
                String low = name.toLowerCase(Locale.ROOT);
                if (low.equals("readme.txt") || low.equals("license.txt") || low.equals("copyright.txt") || low.equals("manifest.json")) {
                    continue;
                }
                if (!isCandidateBibleExt(low)) continue;
                if (++fileCount > 120) break;
                File out = File.createTempFile("obs_bible_", "_" + sanitizeSlug(stripExtension(name)) + getExt(low), ctx.getCacheDir());
                tempFiles.add(out);
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = zis.read(buf)) > 0) {
                        totalUnpacked += n;
                        if (totalUnpacked > MAX_IMPORT_BYTES) {
                            throw new IOException("The uncompressed ZIP file exceeds the 64 MB limit.");
                        }
                        fos.write(buf, 0, n);
                    }
                }
                extracted.add(out);
                origNames.add(low);
            }
        }
        if (extracted.isEmpty()) {
            throw new IOException("The ZIP file does not contain supported Bible files. " + SUPPORTED_FORMATS_HELP);
        }

        // Multi-file USFM/SFM or multi-book XML archive (e.g., eBible.org 66-book USFM ZIP)
        int usfmCount = 0;
        for (String n : origNames) {
            if (n.endsWith(".usfm") || n.endsWith(".sfm")) usfmCount++;
        }
        if (usfmCount >= 2 || extracted.size() >= 10) {
            ParsedBible merged = new ParsedBible();
            for (int i = 0; i < extracted.size(); ++i) {
                try {
                    merged.mergeFrom(parseAnyBibleFile(ctx, extracted.get(i), origNames.get(i)));
                } catch (Throwable ignored) {}
            }
            return merged;
        }

        // Single main Bible file inside ZIP/VPC: try largest candidate first
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < extracted.size(); ++i) order.add(i);
        Collections.sort(order, (a, b) -> Long.compare(extracted.get(b).length(), extracted.get(a).length()));
        Throwable lastErr = null;
        for (int idx : order) {
            try {
                ParsedBible p = parseAnyBibleFile(ctx, extracted.get(idx), origNames.get(idx));
                if (p.verses.size() >= 10) return p;
            } catch (Throwable t) {
                lastErr = t;
            }
        }
        if (lastErr instanceof EncryptedBibleException) throw (EncryptedBibleException) lastErr;
        return new ParsedBible();
    }

    private static boolean isCandidateBibleExt(String low) {
        return low.endsWith(".xml") || low.endsWith(".xmm") || low.endsWith(".osis") || low.endsWith(".usfx")
            || low.endsWith(".usfm") || low.endsWith(".sfm")
            || low.endsWith(".json") || low.endsWith(".fsb")
            || low.endsWith(".tsv") || low.endsWith(".csv") || low.endsWith(".txt") || low.endsWith(".bib")
            || low.endsWith(".ont") || low.endsWith(".nt") || low.endsWith(".ot")
            || low.endsWith(".ontx") || low.endsWith(".ntx") || low.endsWith(".otx")
            || low.endsWith(".sqlite") || low.endsWith(".sqlite3")
            || low.endsWith(".bblx") || low.endsWith(".bbli") || low.endsWith(".bbl")
            || low.endsWith(".mybible") || low.endsWith(".db");
    }

    // ---- SQLite (MyBible, MySword, e-Sword .bblx/.bbli, OpenLP, generic) ----
    private static ParsedBible parseSqliteBible(File file) throws Exception {
        ParsedBible out = new ParsedBible();
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(file.getAbsolutePath(), null,
                SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS);

            // Optional metadata tables: MyBible `info`, e-Sword/MySword `Details`, OpenLP `metadata`
            try (Cursor c = db.rawQuery("SELECT name, value FROM info", null)) {
                while (c.moveToNext()) {
                    String k = c.getString(0) != null ? c.getString(0).toLowerCase(Locale.ROOT) : "";
                    String v = c.getString(1) != null ? c.getString(1).trim() : "";
                    if (v.isEmpty()) continue;
                    if (("description".equals(k) || "title".equals(k) || "name".equals(k)) && out.detectedName.isEmpty()) out.detectedName = v;
                    if (("abbreviation".equals(k) || "abbr".equals(k) || "shortname".equals(k)) && out.detectedAbbr.isEmpty()) out.detectedAbbr = v;
                }
            } catch (Throwable ignored) {}
            try (Cursor c = db.rawQuery("SELECT Title, Abbreviation, Description FROM Details LIMIT 1", null)) {
                if (c.moveToFirst()) {
                    String title = c.getString(0) != null ? c.getString(0).trim() : "";
                    String abbr = c.getString(1) != null ? c.getString(1).trim() : "";
                    String desc = c.getString(2) != null ? c.getString(2).trim() : "";
                    if (out.detectedName.isEmpty()) out.detectedName = !title.isEmpty() ? title : desc;
                    if (out.detectedAbbr.isEmpty() && !abbr.isEmpty()) out.detectedAbbr = abbr;
                }
            } catch (Throwable ignored) {}
            try (Cursor c = db.rawQuery("SELECT key, value FROM metadata", null)) {
                while (c.moveToNext()) {
                    String k = c.getString(0) != null ? c.getString(0).toLowerCase(Locale.ROOT) : "";
                    String v = c.getString(1) != null ? c.getString(1).trim() : "";
                    if (v.isEmpty()) continue;
                    if (("name".equals(k) || "title".equals(k)) && out.detectedName.isEmpty()) out.detectedName = v;
                    if (("abbreviation".equals(k) || "abbr".equals(k)) && out.detectedAbbr.isEmpty()) out.detectedAbbr = v;
                }
            } catch (Throwable ignored) {}

            // OpenLP / relational book mapping table (`book` or `books`: id -> canonical 0..65)
            Map<Integer, Integer> bookIdToCanonical = new HashMap<>();
            for (String bt : new String[]{"book", "books"}) {
                try (Cursor ti = db.rawQuery("PRAGMA table_info(" + bt + ")", null)) {
                    List<String> cols = new ArrayList<>();
                    while (ti.moveToNext()) {
                        String cn = ti.getString(1);
                        if (cn != null) cols.add(cn);
                    }
                    String colId = findCol(cols, "id", "book_id", "book_number");
                    String colRef = findCol(cols, "book_reference_id", "number");
                    String colName = findCol(cols, "name", "long_name", "short_name", "title");
                    if (colId != null && (colRef != null || colName != null)) {
                        String sql = "SELECT " + colId
                            + (colRef != null ? ", " + colRef : ", NULL")
                            + (colName != null ? ", " + colName : ", NULL")
                            + " FROM " + bt;
                        try (Cursor bc = db.rawQuery(sql, null)) {
                            while (bc.moveToNext()) {
                                int id = bc.getInt(0);
                                int canon = -1;
                                if (!bc.isNull(1)) canon = resolveNumericBook(bc.getInt(1), false);
                                if (canon < 0 && !bc.isNull(2)) canon = resolveBookName(bc.getString(2));
                                if (canon >= 0) bookIdToCanonical.put(id, canon);
                            }
                        }
                        if (!bookIdToCanonical.isEmpty()) break;
                    }
                } catch (Throwable ignored) {}
            }

            // Build candidate table list: known names first + dynamic discovery from sqlite_master
            List<String> candidateTables = new ArrayList<>();
            Collections.addAll(candidateTables, "verses", "Bible", "bible", "verse", "scripture", "t_rvr", "t_kjv", "biblia");
            try (Cursor mc = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null)) {
                while (mc.moveToNext()) {
                    String tn = mc.getString(0);
                    if (tn != null && !tn.startsWith("sqlite_") && !candidateTables.contains(tn)) {
                        candidateTables.add(tn);
                    }
                }
            } catch (Throwable ignored) {}

            String tableName = null;
            String colBook = null, colChap = null, colVerse = null, colText = null;
            for (String cand : candidateTables) {
                if (!cand.matches("[A-Za-z0-9_]+")) continue;
                try (Cursor ti = db.rawQuery("PRAGMA table_info(\"" + cand + "\")", null)) {
                    if (!ti.moveToFirst()) continue;
                    List<String> cols = new ArrayList<>();
                    do {
                        String cn = ti.getString(1);
                        if (cn != null) cols.add(cn);
                    } while (ti.moveToNext());
                    String b = findCol(cols, "book_number", "book_id", "book", "b", "libro");
                    String ch = findCol(cols, "chapter", "chapter_number", "c", "capitulo");
                    String vs = findCol(cols, "verse", "verse_number", "v", "versiculo");
                    String tx = findCol(cols, "text", "scripture", "t", "content", "texto", "verse_text");
                    if (b != null && ch != null && vs != null && tx != null) {
                        tableName = cand;
                        colBook = b; colChap = ch; colVerse = vs; colText = tx;
                        break;
                    }
                } catch (Throwable ignored) {}
            }
            if (tableName == null) {
                throw new IOException("No verse table was found in the SQLite database.");
            }

            List<int[]> rawNums = new ArrayList<>();
            List<String> rawTexts = new ArrayList<>();
            int minBook = Integer.MAX_VALUE, maxBook = Integer.MIN_VALUE;
            String query = "SELECT \"" + colBook + "\", \"" + colChap + "\", \"" + colVerse + "\", \"" + colText
                + "\" FROM \"" + tableName + "\"";
            try (Cursor c = db.rawQuery(query, null)) {
                while (c.moveToNext()) {
                    String bStr = c.getString(0);
                    if (bStr == null) continue;
                    int bVal;
                    try {
                        bVal = Integer.parseInt(bStr.trim());
                    } catch (Throwable notInt) {
                        bVal = resolveBookName(bStr);
                        if (bVal < 0) continue;
                        rawNums.add(new int[]{-(bVal + 1), c.getInt(1), c.getInt(2)});
                        rawTexts.add(c.getString(3));
                        continue;
                    }
                    if (!bookIdToCanonical.isEmpty() && bookIdToCanonical.containsKey(bVal)) {
                        int mapped = bookIdToCanonical.get(bVal);
                        rawNums.add(new int[]{-(mapped + 1), c.getInt(1), c.getInt(2)});
                        rawTexts.add(c.getString(3));
                        continue;
                    }
                    if (bVal < minBook) minBook = bVal;
                    if (bVal > maxBook) maxBook = bVal;
                    rawNums.add(new int[]{bVal, c.getInt(1), c.getInt(2)});
                    rawTexts.add(c.getString(3));
                }
            }

            boolean myBibleNumbering = maxBook >= 100;
            boolean zeroBased = !myBibleNumbering && minBook == 0 && maxBook < BOOK_COUNT;
            for (int i = 0; i < rawNums.size(); ++i) {
                int[] row = rawNums.get(i);
                int bIdx;
                if (row[0] < 0) {
                    bIdx = (-row[0]) - 1;
                } else if (myBibleNumbering) {
                    Integer mapped = MYBIBLE_BOOK_MAP.get(row[0]);
                    bIdx = mapped != null ? mapped : -1;
                } else {
                    bIdx = zeroBased ? row[0] : (row[0] - 1);
                }
                out.add(bIdx, row[1], row[2], rawTexts.get(i));
            }
        } finally {
            if (db != null) db.close();
        }
        return out;
    }

    private static String findCol(List<String> cols, String... names) {
        for (String want : names) {
            for (String c : cols) {
                if (c.equalsIgnoreCase(want)) return c;
            }
        }
        return null;
    }

    // ---- XML (OpenSong .xmm, Zefania, OSIS container & milestones, Beblia, USFX, VerseVIEW, EasySlides) ----
    private static ParsedBible parseXmlBible(File file) throws Exception {
        ParsedBible out = new ParsedBible();
        String xmlText = readAllTextAuto(file);
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        p.setInput(new StringReader(xmlText));

        int curBook = -1, curChap = -1, curVerse = -1;
        int sequentialBook = 0;
        boolean inVerse = false;
        boolean inMilestone = false;
        boolean inTitle = false, inIdentifier = false;
        int skipNoteDepth = 0;
        StringBuilder verseBuf = new StringBuilder();
        StringBuilder metaBuf = new StringBuilder();

        int ev = p.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String tag = stripNs(p.getName()).toLowerCase(Locale.ROOT);
                if (skipNoteDepth > 0) {
                    skipNoteDepth++;
                } else if (inVerse && ("note".equals(tag) || "f".equals(tag) || "rf".equals(tag) || "x".equals(tag))) {
                    skipNoteDepth = 1;
                } else if ("xmlbible".equals(tag) || "bible".equals(tag) || "osis".equals(tag) || "usfx".equals(tag)) {
                    String bn = attrAny(p, "biblename", "name", "translation", "title", "version");
                    if (!bn.isEmpty() && out.detectedName.isEmpty()) out.detectedName = bn;
                    String ab = attrAny(p, "abbr", "abbreviation", "id", "shortname");
                    if (!ab.isEmpty() && out.detectedAbbr.isEmpty()) out.detectedAbbr = ab;
                } else if ("title".equals(tag) && curBook < 0) {
                    inTitle = true; metaBuf.setLength(0);
                } else if ("identifier".equals(tag) && curBook < 0) {
                    inIdentifier = true; metaBuf.setLength(0);
                } else if ("biblebook".equals(tag) || "book".equals(tag) || "b".equals(tag)
                        || ("div".equals(tag) && "book".equalsIgnoreCase(attrAny(p, "type")))) {
                    if (inVerse && inMilestone) {
                        out.add(curBook, curChap, curVerse, verseBuf.toString());
                        inVerse = false; inMilestone = false; verseBuf.setLength(0);
                    }
                    String bAttr = attrAny(p, "bnumber", "number", "num", "n", "id", "osisid", "bname", "name", "bsname", "sname", "title");
                    int resolved = resolveBookAttr(bAttr, sequentialBook);
                    curBook = resolved;
                    sequentialBook++;
                    curChap = -1;
                } else if ("chapter".equals(tag) || "c".equals(tag) || "ch".equals(tag)) {
                    if (inVerse && inMilestone) {
                        out.add(curBook, curChap, curVerse, verseBuf.toString());
                        inVerse = false; inMilestone = false; verseBuf.setLength(0);
                    }
                    String cAttr = attrAny(p, "cnumber", "number", "num", "n", "id", "osisid");
                    if (cAttr.contains(".")) {
                        String[] parts = cAttr.split("\\.");
                        if (parts.length >= 2) {
                            int rb = resolveBookName(parts[0]);
                            if (rb >= 0) curBook = rb;
                            cAttr = parts[1];
                        }
                    }
                    int parsedC = parsePositiveInt(cAttr, -1);
                    if (parsedC > 0) curChap = parsedC;
                } else if ("ve".equals(tag)) {
                    if (inVerse) {
                        out.add(curBook, curChap, curVerse, verseBuf.toString());
                        inVerse = false; inMilestone = false; verseBuf.setLength(0);
                    }
                } else if ("vers".equals(tag) || "verse".equals(tag) || "v".equals(tag) || "ver".equals(tag)) {
                    String eid = attrAny(p, "eid");
                    if (!eid.isEmpty()) {
                        if (inVerse) {
                            out.add(curBook, curChap, curVerse, verseBuf.toString());
                            inVerse = false; inMilestone = false; verseBuf.setLength(0);
                        }
                    } else {
                        if (inVerse && inMilestone) {
                            out.add(curBook, curChap, curVerse, verseBuf.toString());
                            inVerse = false; inMilestone = false; verseBuf.setLength(0);
                        }
                        boolean milestoneStart = !attrAny(p, "sid").isEmpty() || p.isEmptyElementTag();
                        String osis = attrAny(p, "osisid");
                        if (!osis.isEmpty() && osis.contains(".")) {
                            String[] parts = osis.split("\\.");
                            if (parts.length >= 3) {
                                int rb = resolveBookName(parts[0]);
                                int rc = parsePositiveInt(parts[1], -1);
                                int rv = parsePositiveInt(parts[2], -1);
                                if (rb >= 0 && rc > 0 && rv > 0) {
                                    curBook = rb; curChap = rc; curVerse = rv;
                                    inVerse = true; inMilestone = milestoneStart; verseBuf.setLength(0);
                                }
                            }
                        } else {
                            String vAttr = attrAny(p, "vnumber", "number", "num", "n", "id");
                            int rv = parsePositiveInt(vAttr, -1);
                            if (rv > 0 && curBook >= 0 && curChap > 0) {
                                curVerse = rv;
                                inVerse = true;
                                inMilestone = milestoneStart;
                                verseBuf.setLength(0);
                            }
                        }
                    }
                }
            } else if (ev == XmlPullParser.TEXT) {
                if (skipNoteDepth == 0) {
                    String t = p.getText();
                    if (t != null) {
                        if (inVerse) verseBuf.append(t);
                        else if (inTitle || inIdentifier) metaBuf.append(t);
                    }
                }
            } else if (ev == XmlPullParser.END_TAG) {
                String tag = stripNs(p.getName()).toLowerCase(Locale.ROOT);
                if (skipNoteDepth > 0) {
                    skipNoteDepth--;
                } else if (inVerse && !inMilestone && ("vers".equals(tag) || "verse".equals(tag) || "v".equals(tag) || "ver".equals(tag))) {
                    out.add(curBook, curChap, curVerse, verseBuf.toString());
                    inVerse = false;
                    verseBuf.setLength(0);
                } else if (inTitle && "title".equals(tag)) {
                    String t = metaBuf.toString().trim();
                    if (!t.isEmpty() && out.detectedName.isEmpty()) out.detectedName = t;
                    inTitle = false;
                } else if (inIdentifier && "identifier".equals(tag)) {
                    String t = metaBuf.toString().trim();
                    if (!t.isEmpty() && out.detectedAbbr.isEmpty()) out.detectedAbbr = t;
                    inIdentifier = false;
                }
            }
            ev = p.next();
        }
        if (inVerse && inMilestone) {
            out.add(curBook, curChap, curVerse, verseBuf.toString());
        }
        return out;
    }

    // ---- USFM / SFM (.usfm, .sfm) ----
    private static final Pattern USFM_VERSE_SPLIT = Pattern.compile("\\\\v\\s+(\\d{1,3})(?:-\\d{1,3})?\\s+");

    private static ParsedBible parseUsfmBible(File file) throws Exception {
        ParsedBible out = new ParsedBible();
        String text = readAllTextAuto(file);
        int curBook = -1;
        int curChap = -1;
        int curVerse = -1;
        StringBuilder curBuf = new StringBuilder();

        String[] lines = text.split("\\r?\\n");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("\\id ")) {
                if (curVerse > 0) { out.add(curBook, curChap, curVerse, cleanUsfmText(curBuf.toString())); curBuf.setLength(0); curVerse = -1; }
                String rest = line.substring(4).trim();
                String code = rest.split("\\s+")[0];
                curBook = resolveBookAttr(code, -1);
                curChap = -1;
            } else if (line.startsWith("\\c ")) {
                if (curVerse > 0) { out.add(curBook, curChap, curVerse, cleanUsfmText(curBuf.toString())); curBuf.setLength(0); curVerse = -1; }
                curChap = parsePositiveInt(line.substring(3).trim().split("\\s+")[0], -1);
            } else if (line.startsWith("\\v ") || line.contains("\\v ")) {
                Matcher m = USFM_VERSE_SPLIT.matcher(line);
                int prevEnd = 0;
                while (m.find()) {
                    if (m.start() > prevEnd && curVerse > 0) {
                        curBuf.append(' ').append(line.substring(prevEnd, m.start()));
                    }
                    if (curVerse > 0) {
                        out.add(curBook, curChap, curVerse, cleanUsfmText(curBuf.toString()));
                        curBuf.setLength(0);
                    }
                    curVerse = parsePositiveInt(m.group(1), -1);
                    prevEnd = m.end();
                }
                if (prevEnd < line.length() && curVerse > 0) {
                    curBuf.append(' ').append(line.substring(prevEnd));
                }
            } else if (curVerse > 0) {
                // Continuation lines (e.g. \p, \q1, \q2, \m, \pi)
                if (line.startsWith("\\s") || line.startsWith("\\mt") || line.startsWith("\\h ")
                        || line.startsWith("\\toc") || line.startsWith("\\r ") || line.startsWith("\\rem ")) {
                    continue;
                }
                String stripped = line.replaceFirst("^\\\\[a-zA-Z0-9]+\\*?\\s*", "");
                if (!stripped.isEmpty()) curBuf.append(' ').append(stripped);
            }
        }
        if (curVerse > 0) {
            out.add(curBook, curChap, curVerse, cleanUsfmText(curBuf.toString()));
        }
        return out;
    }

    private static String cleanUsfmText(String raw) {
        if (raw == null) return "";
        String s = raw;
        s = s.replaceAll("\\\\f\\s.*?\\\\f\\*", " ");
        s = s.replaceAll("\\\\x\\s.*?\\\\x\\*", " ");
        s = s.replaceAll("\\\\fe\\s.*?\\\\fe\\*", " ");
        s = s.replaceAll("\\|[^\\\\\\s]+", "");
        s = s.replaceAll("\\\\\\+?[a-zA-Z0-9]+\\*?\\s?", " ");
        return s;
    }

    // ---- TheWord (.ont / .ot / .nt / .ontx / .otx / .ntx) ----
    private static ParsedBible parseTheWordBible(Context ctx, File file, String lowerName) throws Exception {
        ParsedBible out = new ParsedBible();
        int[][] map = loadCanonicalMap(ctx);
        String text = readAllTextAuto(file);
        String[] rawLines = text.split("\\r?\\n");
        List<String> verseLines = new ArrayList<>(rawLines.length);
        for (String line : rawLines) {
            String trimmed = line.trim();
            if (verseLines.size() >= NT_VERSE_COUNT && trimmed.contains("=")) {
                int eq = trimmed.indexOf('=');
                String key = trimmed.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                String val = trimmed.substring(eq + 1).trim();
                if ("title".equals(key) || "description".equals(key)) {
                    if (out.detectedName.isEmpty() && !val.isEmpty()) out.detectedName = val;
                    continue;
                }
                if ("short.title".equals(key) || "abbreviation".equals(key)) {
                    if (out.detectedAbbr.isEmpty() && !val.isEmpty()) out.detectedAbbr = val;
                    continue;
                }
                if (key.matches("[a-z0-9._-]{2,32}")) continue;
            }
            verseLines.add(line);
        }
        int offset = 0;
        boolean isNtOnly = lowerName.endsWith(".nt") || lowerName.endsWith(".ntx")
            || (verseLines.size() >= NT_VERSE_COUNT - 5 && verseLines.size() <= NT_VERSE_COUNT + 50);
        if (isNtOnly) offset = OT_VERSE_COUNT;
        int limit = Math.min(verseLines.size(), map.length - offset);
        for (int i = 0; i < limit; ++i) {
            int[] coord = map[offset + i];
            out.add(coord[0], coord[1], coord[2], verseLines.get(i));
        }
        return out;
    }

    private static ParsedBible tryParseTheWordIfCanonical(Context ctx, File file) {
        try {
            String text = readAllTextAuto(file);
            String[] lines = text.split("\\r?\\n");
            int n = lines.length;
            boolean matchesCanonical = (n >= FULL_VERSE_COUNT - 5 && n <= FULL_VERSE_COUNT + 100)
                || (n >= OT_VERSE_COUNT - 5 && n <= OT_VERSE_COUNT + 100)
                || (n >= NT_VERSE_COUNT - 5 && n <= NT_VERSE_COUNT + 100);
            if (!matchesCanonical) return null;
            return parseTheWordBible(ctx, file, n < OT_VERSE_COUNT ? ".nt" : ".ont");
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ---- JSON (FreeShow .fsb, VideoPsalm .vpc/.json, book-array, verse-array, nested object) ----
    private static final Pattern TRAILING_COMMA = Pattern.compile(",(\\s*[}\\]])");

    private static ParsedBible parseJsonBible(File file) throws Exception {
        ParsedBible out = new ParsedBible();
        String text = readAllTextAuto(file).trim();
        // VideoPsalm .vpc JSON files frequently contain trailing commas before ] or }
        if (text.contains(",]") || text.contains(",}") || text.contains(",\n]") || text.contains(",\r\n]")) {
            text = TRAILING_COMMA.matcher(text).replaceAll("$1");
        }
        if (text.startsWith("[")) {
            JSONArray arr = new JSONArray(text);
            parseJsonArray(arr, out);
        } else if (text.startsWith("{")) {
            JSONObject obj = new JSONObject(text);
            JSONObject meta = optObjCI(obj, "metadata", "info");
            if (meta != null) {
                out.detectedName = optStrCI(meta, "name", "title", "description", "text");
                out.detectedAbbr = optStrCI(meta, "shortname", "abbreviation", "abbr", "module", "id");
            }
            if (out.detectedName.isEmpty()) out.detectedName = optStrCI(obj, "name", "title", "text", "description");
            if (out.detectedAbbr.isEmpty()) out.detectedAbbr = optStrCI(obj, "abbreviation", "abbr", "shortname", "id");

            JSONArray booksArr = optArrCI(obj, "books", "verses", "data");
            if (booksArr != null) {
                parseJsonArray(booksArr, out);
            } else {
                // Nested object format: { "Genesis": { "1": { "1": "In the beginning..." } } }
                int seqBook = 0;
                Iterator<String> bkIt = obj.keys();
                while (bkIt.hasNext()) {
                    String bkKey = bkIt.next();
                    Object bkVal = obj.opt(bkKey);
                    int bIdx = resolveBookAttr(bkKey, -1);
                    if (bIdx < 0 && bkVal instanceof JSONObject) {
                        if ("metadata".equalsIgnoreCase(bkKey) || "info".equalsIgnoreCase(bkKey)) continue;
                        bIdx = seqBook;
                    }
                    if (bIdx < 0 || bIdx >= BOOK_COUNT) continue;
                    if (bkVal instanceof JSONObject) {
                        seqBook++;
                        JSONObject chMap = (JSONObject) bkVal;
                        Iterator<String> chIt = chMap.keys();
                        while (chIt.hasNext()) {
                            String chKey = chIt.next();
                            int chNum = parsePositiveInt(chKey, -1);
                            if (chNum <= 0) continue;
                            Object vObj = chMap.opt(chKey);
                            if (vObj instanceof JSONObject) {
                                JSONObject vMap = (JSONObject) vObj;
                                Iterator<String> vIt = vMap.keys();
                                while (vIt.hasNext()) {
                                    String vKey = vIt.next();
                                    int vNum = parsePositiveInt(vKey, -1);
                                    if (vNum > 0) out.add(bIdx, chNum, vNum, vMap.optString(vKey, ""));
                                }
                            } else if (vObj instanceof JSONArray) {
                                JSONArray vArr = (JSONArray) vObj;
                                for (int vi = 0; vi < vArr.length(); ++vi) {
                                    out.add(bIdx, chNum, vi + 1, vArr.optString(vi, ""));
                                }
                            }
                        }
                    } else if (bkVal instanceof JSONArray) {
                        seqBook++;
                        parseBookChaptersArray(bIdx, (JSONArray) bkVal, out);
                    }
                }
            }
        }
        return out;
    }

    private static void parseJsonArray(JSONArray arr, ParsedBible out) {
        if (arr == null || arr.length() == 0) return;
        JSONObject first = arr.optJSONObject(0);
        if (first == null) return;
        if (optArrCI(first, "chapters") != null) {
            // Array of book objects: FreeShow, VideoPsalm, or [{name/abbrev/book/Text, chapters/Chapters: [...]}]
            for (int i = 0; i < arr.length(); ++i) {
                JSONObject bk = arr.optJSONObject(i);
                if (bk == null) continue;
                int bIdx = -1;
                int numVal = optIntCI(bk, -1, "number", "id", "book_number");
                if (numVal > 0) bIdx = resolveNumericBook(numVal, false);
                if (bIdx < 0) bIdx = resolveBookName(optStrCI(bk, "name", "book", "text", "abbrev", "abbreviation", "title"));
                if (bIdx < 0 && i < BOOK_COUNT) bIdx = i;
                parseBookChaptersArray(bIdx, optArrCI(bk, "chapters"), out);
            }
            return;
        }
        // Array of verse objects: [{book/book_name, chapter, verse, text/value/scripture}]
        boolean anyZeroBook = false;
        for (int i = 0; i < Math.min(arr.length(), 100); ++i) {
            JSONObject vo = arr.optJSONObject(i);
            if (vo != null && optIntCI(vo, -1, "book", "book_id") == 0) {
                anyZeroBook = true;
                break;
            }
        }
        for (int i = 0; i < arr.length(); ++i) {
            JSONObject vo = arr.optJSONObject(i);
            if (vo == null) continue;
            int bIdx = -1;
            String bName = optStrCI(vo, "book_name", "bookname");
            if (!bName.isEmpty()) bIdx = resolveBookName(bName);
            if (bIdx < 0) {
                Object bRaw = optAnyCI(vo, "book", "book_number", "book_id", "b");
                if (bRaw instanceof Number) {
                    bIdx = resolveNumericBook(((Number) bRaw).intValue(), anyZeroBook);
                } else if (bRaw != null) {
                    bIdx = resolveBookAttr(bRaw.toString(), -1);
                }
            }
            int ch = optIntCI(vo, -1, "chapter", "c");
            int vs = optIntCI(vo, -1, "verse", "v");
            String txt = optStrCI(vo, "text", "value", "scripture", "content", "t");
            out.add(bIdx, ch, vs, txt);
        }
    }

    private static void parseBookChaptersArray(int bIdx, JSONArray chapters, ParsedBible out) {
        if (bIdx < 0 || bIdx >= BOOK_COUNT || chapters == null) return;
        for (int ci = 0; ci < chapters.length(); ++ci) {
            Object chObj = chapters.opt(ci);
            if (chObj instanceof JSONArray) {
                JSONArray verses = (JSONArray) chObj;
                for (int vi = 0; vi < verses.length(); ++vi) {
                    Object vEl = verses.opt(vi);
                    if (vEl instanceof String) {
                        out.add(bIdx, ci + 1, vi + 1, (String) vEl);
                    } else if (vEl instanceof JSONObject) {
                        JSONObject vo = (JSONObject) vEl;
                        int vNum = optIntCI(vo, vi + 1, "verse", "number", "id");
                        out.add(bIdx, ci + 1, vNum, optStrCI(vo, "text", "value", "scripture", "content"));
                    }
                }
            } else if (chObj instanceof JSONObject) {
                JSONObject co = (JSONObject) chObj;
                int chNum = optIntCI(co, ci + 1, "chapter", "number", "id");
                JSONArray verses = optArrCI(co, "verses");
                if (verses != null) {
                    for (int vi = 0; vi < verses.length(); ++vi) {
                        Object vEl = verses.opt(vi);
                        if (vEl instanceof String) {
                            out.add(bIdx, chNum, vi + 1, (String) vEl);
                        } else if (vEl instanceof JSONObject) {
                            JSONObject vo = (JSONObject) vEl;
                            int vNum = optIntCI(vo, vi + 1, "verse", "number", "id");
                            out.add(bIdx, chNum, vNum, optStrCI(vo, "text", "value", "scripture", "content"));
                        }
                    }
                }
            }
        }
    }

    private static Object optAnyCI(JSONObject obj, String... keys) {
        if (obj == null) return null;
        for (String want : keys) {
            if (obj.has(want)) return obj.opt(want);
        }
        Iterator<String> it = obj.keys();
        while (it.hasNext()) {
            String k = it.next();
            for (String want : keys) {
                if (k.equalsIgnoreCase(want)) return obj.opt(k);
            }
        }
        return null;
    }

    private static JSONObject optObjCI(JSONObject obj, String... keys) {
        Object v = optAnyCI(obj, keys);
        return v instanceof JSONObject ? (JSONObject) v : null;
    }

    private static JSONArray optArrCI(JSONObject obj, String... keys) {
        Object v = optAnyCI(obj, keys);
        return v instanceof JSONArray ? (JSONArray) v : null;
    }

    private static String optStrCI(JSONObject obj, String... keys) {
        Object v = optAnyCI(obj, keys);
        return (v != null && v != JSONObject.NULL) ? v.toString().trim() : "";
    }

    private static int optIntCI(JSONObject obj, int fallback, String... keys) {
        Object v = optAnyCI(obj, keys);
        if (v instanceof Number) return ((Number) v).intValue();
        if (v instanceof String) return parsePositiveInt((String) v, fallback);
        return fallback;
    }

    // ---- Delimited text (TSV, CSV, semicolon, pipe, or "Book ch:v text") ----
    private static final Pattern REF_LINE_PATTERN = Pattern.compile("^([^\\t:]{2,40}?)\\s+(\\d{1,3}):(\\d{1,3})(?:\\s+|\\t+)(.+)$");

    private static ParsedBible parseDelimitedTextBible(File file, boolean preferCsv) throws Exception {
        ParsedBible out = new ParsedBible();
        String allText = readAllTextAuto(file);
        String[] rawLines = allText.split("\\r?\\n");
        int maxLines = Math.min(rawLines.length, 60000);

        boolean anyZeroBook = false;
        for (int i = 0; i < Math.min(maxLines, 25); ++i) {
            String l = rawLines[i].trim();
            if (l.startsWith("0\t") || l.startsWith("0,") || l.startsWith("\"0\",")
                    || l.startsWith("0;") || l.startsWith("0|")) {
                anyZeroBook = true;
                break;
            }
        }

        for (int li = 0; li < maxLines; ++li) {
            String line = rawLines[li].trim();
            if (line.isEmpty() || line.startsWith("#") || line.length() > 4096) continue;

            // 1. Tab-separated (4 cols: book\tch\tv\ttext)
            int t1 = line.indexOf('\t');
            if (t1 > 0 && !preferCsv) {
                int t2 = line.indexOf('\t', t1 + 1);
                int t3 = t2 > t1 ? line.indexOf('\t', t2 + 1) : -1;
                if (t3 > t2) {
                    int bIdx = resolveBookColumn(line.substring(0, t1).trim(), anyZeroBook);
                    int ch = parsePositiveInt(line.substring(t1 + 1, t2).trim(), -1);
                    int vs = parsePositiveInt(line.substring(t2 + 1, t3).trim(), -1);
                    if (bIdx >= 0 && ch > 0 && vs > 0) {
                        out.add(bIdx, ch, vs, line.substring(t3 + 1));
                        continue;
                    }
                }
            }

            // 2. Pipe-separated (4 cols: book|ch|v|text)
            int p1 = line.indexOf('|');
            if (p1 > 0) {
                int p2 = line.indexOf('|', p1 + 1);
                int p3 = p2 > p1 ? line.indexOf('|', p2 + 1) : -1;
                if (p3 > p2) {
                    int bIdx = resolveBookColumn(line.substring(0, p1).trim(), anyZeroBook);
                    int ch = parsePositiveInt(line.substring(p1 + 1, p2).trim(), -1);
                    int vs = parsePositiveInt(line.substring(p2 + 1, p3).trim(), -1);
                    if (bIdx >= 0 && ch > 0 && vs > 0) {
                        out.add(bIdx, ch, vs, line.substring(p3 + 1));
                        continue;
                    }
                }
            }

            // 3. CSV comma or semicolon (4 cols: book,ch,v,text or book;ch;v;text)
            char sep = (preferCsv || line.indexOf(',') > 0) ? ',' : (line.indexOf(';') > 0 ? ';' : 0);
            if (sep == ',' && line.indexOf(';') > 0) {
                // CSV exports with Spanish regional settings use ';' when no comma appears early.
                int firstComma = line.indexOf(',');
                int firstSemi = line.indexOf(';');
                if (firstSemi > 0 && (firstComma < 0 || firstSemi < firstComma)) sep = ';';
            }
            if (sep != 0) {
                List<String> cols = parseSeparatedLine(line, sep);
                if (cols.size() >= 4) {
                    int bIdx = resolveBookColumn(cols.get(0).trim(), anyZeroBook);
                    int ch = parsePositiveInt(cols.get(1).trim(), -1);
                    int vs = parsePositiveInt(cols.get(2).trim(), -1);
                    if (bIdx >= 0 && ch > 0 && vs > 0) {
                        StringBuilder txt = new StringBuilder(cols.get(3));
                        for (int k = 4; k < cols.size(); ++k) txt.append(sep).append(cols.get(k));
                        out.add(bIdx, ch, vs, txt.toString());
                        continue;
                    }
                }
            }

            // 4. Free reference line: "Juan 3:16 Porque de tal manera..."
            if (line.indexOf(':') > 0) {
                Matcher m = REF_LINE_PATTERN.matcher(line);
                if (m.matches()) {
                    int bIdx = resolveBookName(m.group(1).trim());
                    int ch = parsePositiveInt(m.group(2), -1);
                    int vs = parsePositiveInt(m.group(3), -1);
                    if (bIdx >= 0 && ch > 0 && vs > 0) {
                        out.add(bIdx, ch, vs, m.group(4));
                    }
                }
            }
        }
        return out;
    }

    private static List<String> parseSeparatedLine(String line, char sep) {
        List<String> cols = new ArrayList<>(4);
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); ++i) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cur.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == sep) {
                    cols.add(cur.toString());
                    cur.setLength(0);
                } else {
                    cur.append(c);
                }
            }
        }
        cols.add(cur.toString());
        return cols;
    }

    private static File decompressGzipToTemp(Context ctx, File gzFile) throws IOException {
        String base = gzFile.getName();
        if (base.toLowerCase(Locale.ROOT).endsWith(".gz")) base = base.substring(0, base.length() - 3);
        File out = File.createTempFile("obs_bible_", "_" + sanitizeSlug(stripExtension(base)) + getExt(base.toLowerCase(Locale.ROOT)), ctx.getCacheDir());
        long total = 0;
        try (GZIPInputStream gis = new GZIPInputStream(new BufferedInputStream(new FileInputStream(gzFile)));
             FileOutputStream fos = new FileOutputStream(out)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = gis.read(buf)) > 0) {
                total += n;
                if (total > MAX_IMPORT_BYTES) {
                    out.delete();
                    throw new IOException("Uncompressed file exceeds the 64 MB limit.");
                }
                fos.write(buf, 0, n);
            }
        }
        return out;
    }

    private static byte[] readBounded(InputStream in, long maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[32768];
        int n;
        long total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > maxBytes) throw new IOException("File exceeds the allowed limit.");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static String cleanVerseText(String raw) {
        if (raw == null) return "";
        String s = raw;
        // Strip TheWord / MySword / e-Sword footnotes, headings, Strong's numbers, and RTF formatting
        if (s.indexOf('<') >= 0) {
            s = P_RF.matcher(s).replaceAll(" ");
            s = P_TS.matcher(s).replaceAll(" ");
            s = P_F.matcher(s).replaceAll(" ");
            s = P_WHGT.matcher(s).replaceAll(" ");
            s = P_TAGS.matcher(s).replaceAll(" ");
        }
        if (s.contains("\\") && (s.contains("\\cf") || s.contains("\\par") || s.contains("\\i") || s.contains("\\'"))) {
            s = decodeRtfSimple(s);
        }
        if (s.indexOf('{') >= 0) {
            s = P_BRACES.matcher(s).replaceAll(" ");
        }
        s = s.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
        s = P_MULTI_SPACE.matcher(s).replaceAll(" ").trim();
        return s;
    }

    private static String decodeRtfSimple(String raw) {
        // Decode e-Sword RTF \'xx hex escapes (Windows-1252) and strip RTF control words
        StringBuilder sb = new StringBuilder(raw.length());
        int len = raw.length();
        for (int i = 0; i < len; ++i) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < len) {
                char next = raw.charAt(i + 1);
                if (next == '\'' && i + 3 < len) {
                    try {
                        int hex = Integer.parseInt(raw.substring(i + 2, i + 4), 16);
                        sb.append((char) hex);
                        i += 3;
                        continue;
                    } catch (NumberFormatException ignored) {}
                } else if (next == 'u' && i + 2 < len && (Character.isDigit(raw.charAt(i + 2)) || raw.charAt(i + 2) == '-')) {
                    int j = i + 2;
                    if (raw.charAt(j) == '-') j++;
                    while (j < len && Character.isDigit(raw.charAt(j))) j++;
                    try {
                        int code = Integer.parseInt(raw.substring(i + 2, j));
                        if (code < 0) code += 65536;
                        sb.append((char) code);
                        i = (j < len && raw.charAt(j) == '?') ? j : j - 1;
                        continue;
                    } catch (NumberFormatException ignored) {}
                } else if (Character.isLetter(next)) {
                    int j = i + 1;
                    while (j < len && Character.isLetter(raw.charAt(j))) j++;
                    if (j < len && raw.charAt(j) == '-') j++;
                    while (j < len && Character.isDigit(raw.charAt(j))) j++;
                    if (j < len && raw.charAt(j) == ' ') j++;
                    sb.append(' ');
                    i = j - 1;
                    continue;
                }
            }
            if (c != '{' && c != '}') sb.append(c);
        }
        return sb.toString();
    }

    private static int resolveBookColumn(String raw, boolean zeroBased) {
        if (raw == null || raw.isEmpty()) return -1;
        try {
            return resolveNumericBook(Integer.parseInt(raw), zeroBased);
        } catch (NumberFormatException ignored) {
            return resolveBookName(raw);
        }
    }

    private static int resolveNumericBook(int num, boolean zeroBased) {
        if (num >= 100) {
            Integer m = MYBIBLE_BOOK_MAP.get(num);
            return m != null ? m : -1;
        }
        if (zeroBased) return (num >= 0 && num < BOOK_COUNT) ? num : -1;
        return (num >= 1 && num <= BOOK_COUNT) ? (num - 1) : -1;
    }

    private static int resolveBookAttr(String attr, int fallbackSeq) {
        if (attr != null && !attr.isEmpty()) {
            String trimmed = attr.trim();
            try {
                int num = Integer.parseInt(trimmed);
                int r = resolveNumericBook(num, false);
                if (r >= 0) return r;
            } catch (NumberFormatException ignored) {}
            int byName = resolveBookName(trimmed);
            if (byName >= 0) return byName;
        }
        return (fallbackSeq >= 0 && fallbackSeq < BOOK_COUNT) ? fallbackSeq : -1;
    }

    private static int resolveBookName(String raw) {
        if (raw == null || raw.isEmpty()) return -1;
        String norm = normalize(raw).replaceAll("[._-]+", " ").replaceAll("\\s+", " ").trim();
        Integer exact = BOOK_ALIAS_MAP.get(norm);
        if (exact != null) return exact;
        String compact = norm.replace(" ", "");
        exact = BOOK_ALIAS_MAP.get(compact);
        if (exact != null) return exact;
        return -1;
    }

    private static String attrAny(XmlPullParser p, String... names) {
        for (int i = 0; i < p.getAttributeCount(); ++i) {
            String an = stripNs(p.getAttributeName(i)).toLowerCase(Locale.ROOT);
            for (String want : names) {
                if (want.equals(an)) {
                    String val = p.getAttributeValue(i);
                    if (val != null && !val.trim().isEmpty()) return val.trim();
                }
            }
        }
        return "";
    }

    private static String stripNs(String name) {
        if (name == null) return "";
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private static String stripBom(String s) {
        return (s != null && !s.isEmpty() && s.charAt(0) == '\uFEFF') ? s.substring(1) : (s != null ? s : "");
    }

    private static int parsePositiveInt(String s, int fallback) {
        if (s == null || s.isEmpty()) return fallback;
        try {
            int v = Integer.parseInt(P_NON_DIGIT.matcher(s).replaceAll(""));
            return v > 0 ? v : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String getExt(String lower) {
        int dot = lower.lastIndexOf('.');
        return dot >= 0 ? lower.substring(dot) : ".txt";
    }

    private static String prettifyFilename(String base) {
        String clean = base.replaceFirst("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}_", "");
        clean = clean.replaceFirst("^obs_bible_\\d+_", "");
        clean = clean.replaceFirst("^[0-9a-fA-F]{8,16}_", "");
        clean = clean.replaceFirst("^(?:import_)?\\d{10,}_", "");
        clean = clean.replace('_', ' ').replace('-', ' ').replaceAll("\\s+", " ").trim();
        return clean.isEmpty() ? "Imported Bible" : clean;
    }

    private static String deriveAbbr(String name, String fallback) {
        String src = (name != null && !name.trim().isEmpty()) ? name.trim() : fallback;
        String clean = src.replaceAll("[^A-Za-z0-9 ]", "").trim();
        if (clean.length() <= 8 && !clean.contains(" ")) return clean.toUpperCase(Locale.ROOT);
        String[] parts = clean.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (part.matches("\\d+")) sb.append(part);
            else sb.append(Character.toUpperCase(part.charAt(0)));
        }
        String res = sb.toString();
        if (res.length() < 2) res = clean.replace(" ", "").toUpperCase(Locale.ROOT);
        if (res.length() > 8) res = res.substring(0, 8);
        return res.isEmpty() ? "CUSTOM" : res;
    }

    private static String sanitizeSlug(String raw) {
        String n = normalize(raw).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (n.isEmpty()) n = "bible";
        if (n.length() > 32) n = n.substring(0, 32);
        return n;
    }

    private static String makeUniqueId(String abbr, String name) {
        String base = sanitizeSlug(abbr.isEmpty() ? name : abbr);
        if (BUILTIN_ID.equals(base)) base = base + "_custom";
        String cand = base;
        int idx = 2;
        while (sVersions.containsKey(cand)) {
            cand = base + "_" + idx++;
        }
        return cand;
    }

    public static synchronized boolean hasDeuterocanonical(Context ctx) {
        ensureLoaded(ctx);
        for (int i = 66; i < BOOK_COUNT; ++i) {
            if (sBooks[i] != null && !sBooks[i].isEmpty()) return true;
        }
        return false;
    }

    public static synchronized String[] getActiveBookNames(Context ctx) {
        int count = hasDeuterocanonical(ctx) ? BOOK_COUNT : 66;
        String[] out = new String[count];
        System.arraycopy(BOOK_NAMES, 0, out, 0, count);
        return out;
    }

    public static synchronized int getChapterCount(Context ctx, int bookIdx) {
        ensureLoaded(ctx);
        if (bookIdx < 0 || bookIdx >= BOOK_COUNT || sBooks[bookIdx] == null) return 1;
        return Math.max(1, sBooks[bookIdx].size());
    }

    public static synchronized int getVerseCount(Context ctx, int bookIdx, int chapter) {
        ensureLoaded(ctx);
        if (bookIdx < 0 || bookIdx >= BOOK_COUNT || sBooks[bookIdx] == null) return 1;
        int ci = chapter - 1;
        if (ci < 0 || ci >= sBooks[bookIdx].size()) return 1;
        return Math.max(1, sBooks[bookIdx].get(ci).size());
    }

    public static synchronized String getRangeText(Context ctx, int bookIdx, int chapter, int vStart, int vEnd) {
        ensureLoaded(ctx);
        if (bookIdx < 0 || bookIdx >= BOOK_COUNT || sBooks[bookIdx] == null) return "";
        int ci = Math.max(0, Math.min(sBooks[bookIdx].size() - 1, chapter - 1));
        if (ci < 0 || sBooks[bookIdx].isEmpty()) return "";
        List<String> verses = sBooks[bookIdx].get(ci);
        if (verses.isEmpty()) return "";
        int a = Math.max(1, Math.min(verses.size(), vStart));
        int b = Math.max(a, Math.min(verses.size(), Math.max(a, vEnd)));
        StringBuilder sb = new StringBuilder();
        for (int v = a; v <= b; ++v) {
            if (sb.length() > 0) sb.append(' ');
            if (b > a) sb.append(v).append(' ');
            sb.append(verses.get(v - 1));
        }
        return sb.toString();
    }

    public static String formatRef(int bookIdx, int chapter, int vStart, int vEnd) {
        int bi = Math.max(0, Math.min(BOOK_NAMES.length - 1, bookIdx));
        String ref = BOOK_NAMES[bi] + " " + Math.max(1, chapter) + ":" + Math.max(1, vStart);
        if (vEnd > vStart) ref += "-" + vEnd;
        return ref;
    }

    public static synchronized int[] stepVerse(Context ctx, int bookIdx, int chapter, int verse, int delta) {
        ensureLoaded(ctx);
        int maxBook = hasDeuterocanonical(ctx) ? (BOOK_COUNT - 1) : 65;
        int b = Math.max(0, Math.min(maxBook, bookIdx));
        int c = Math.max(1, Math.min(getChapterCount(ctx, b), chapter));
        int v = Math.max(1, Math.min(getVerseCount(ctx, b, c), verse)) + delta;
        if (v > getVerseCount(ctx, b, c)) {
            if (c < getChapterCount(ctx, b)) { c++; v = 1; }
            else if (b < maxBook) {
                int nb = b + 1;
                while (nb <= maxBook && (sBooks[nb] == null || sBooks[nb].isEmpty())) nb++;
                if (nb <= maxBook) { b = nb; c = 1; v = 1; }
                else { v = getVerseCount(ctx, b, c); }
            } else { v = getVerseCount(ctx, b, c); }
        } else if (v < 1) {
            if (c > 1) { c--; v = getVerseCount(ctx, b, c); }
            else if (b > 0) {
                int pb = b - 1;
                while (pb >= 0 && (sBooks[pb] == null || sBooks[pb].isEmpty())) pb--;
                if (pb >= 0) { b = pb; c = getChapterCount(ctx, b); v = getVerseCount(ctx, b, c); }
                else { v = 1; }
            } else { v = 1; }
        }
        return new int[]{b, c, v};
    }

    public static synchronized List<VerseEntry> search(Context ctx, String query, int maxResults) {
        ensureLoaded(ctx);
        List<VerseEntry> out = new ArrayList<>();
        if (query == null || query.trim().length() < 2) return out;
        String q = normalize(query.trim());
        for (int bi = 0; bi < BOOK_NAMES.length; ++bi) {
            String bn = normalize(BOOK_NAMES[bi]);
            if (q.startsWith(bn + " ")) {
                String rest = q.substring(bn.length()).trim();
                String[] parts = rest.split("[:\\s]+");
                if (parts.length >= 2) {
                    try {
                        int ch = Integer.parseInt(parts[0]);
                        int vs = Integer.parseInt(parts[1].split("-")[0]);
                        String t = getRangeText(ctx, bi, ch, vs, vs);
                        if (!t.isEmpty()) {
                            out.add(new VerseEntry(bi, ch, vs, t));
                            return out;
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        for (VerseEntry e : sAll) {
            if (e.norm.contains(q)) {
                out.add(e);
                if (out.size() >= maxResults) break;
            }
        }
        return out;
    }

    private static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD);
        return P_DIACRITICS.matcher(n).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private BibleDatabase() {}
}
