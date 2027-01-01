package com.songliste.platinum;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int BG = 0xFF14121F, CARD = 0xFF211D33, ACCENT = 0xFFFFC53D,
            TEXT = 0xFFF5F3FF, MUTED = 0xFFB0A9C9;
    private static final int REQ_IMPORT = 1;
    private static final String[] FAMILIES = {"KS5", "KS40", "KS100"};
    private static final String[] FAMILY_NAMES = {
            "KS-5 / KS-10 / Junior Lite / Junior 2 / LX15 / CX15",
            "KS-40 / KBOX-2 / KBOX-3",
            "KS-100 Minibox / KS-10 Mini SD"};
    private static final String[] SORTS_EN = {"Title", "Artist", "Number", "Newest first"},
            SORTS_DE = {"Titel", "Interpret", "Nummer", "Neueste zuerst"};
    private static final String[] FIELDS_EN = {"All", "Title", "Artist", "Number"},
            FIELDS_DE = {"Alles", "Titel", "Interpret", "Nummer"};
    private static final String REPO = "Mikalikan/karaoke-songlist";

    private SharedPreferences prefs;
    private List<Song> bundled = new ArrayList<>(), master = new ArrayList<>();
    private final List<Song> imported = new ArrayList<>();
    private List<Song> shown = new ArrayList<>();
    private Set<String> favorites = new HashSet<>();
    private int family, sort, field;
    private final TextView[] fieldChips = new TextView[4];
    private boolean onlyFavorites, loaded;

    private final List<QueueItem> queue = new ArrayList<>();
    private TextView queueChip;

    private EditText search;
    private TextView device, count, sortChip, favChip, empty;
    private ListView list;
    private final SongAdapter adapter = new SongAdapter();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("app", MODE_PRIVATE);
        Song.german = "de".equals(prefs.getString("lang", "en"));
        field = Math.max(0, Math.min(3, prefs.getInt("field", 0)));
        family = Math.max(0, Math.min(FAMILIES.length - 1, prefs.getInt("family", 0)));
        sort = Math.max(0, Math.min(SORTS_EN.length - 1, prefs.getInt("sort", 0)));
        favorites = new HashSet<>(prefs.getStringSet("fav", Collections.<String>emptySet()));
        queue.addAll(QueueItem.load(prefs.getString("queue", "[]")));
        buildUi();
        updateQueue();
        load(true);
        checkUpdate(false);
    }

    /** Laedt nur die Liste des gewaehlten Geraets, im Hintergrund. */
    private void load(final boolean first) {
        final int fam = family;
        loaded = false;
        master = new ArrayList<>();
        refresh();
        new Thread(() -> {
            final ArrayList<Song> a = new ArrayList<>(27000);
            final List<Song> b = new ArrayList<>();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(
                    getAssets().open(FAMILIES[fam] + ".tsv"), StandardCharsets.UTF_8), 32768)) {
                for (String line; (line = in.readLine()) != null; ) {
                    Song s = Song.fromAsset(line);
                    if (s != null) a.add(s);
                }
            } catch (IOException e) {
                runOnUiThread(() -> toast(t("Could not load the song list.", "Songliste konnte nicht geladen werden.")));
            }
            if (first && importFile().exists()) {
                try (InputStream in = new FileInputStream(importFile())) {
                    b.addAll(Song.parseCsv(new String(readAll(in), StandardCharsets.UTF_8)));
                } catch (IOException e) {
                    runOnUiThread(() -> toast(t("Could not load the imported list.", "Importierte Liste konnte nicht geladen werden.")));
                }
            }
            runOnUiThread(() -> {
                if (first) imported.addAll(b);
                if (fam != family) return;
                bundled = a;
                loaded = true;
                rebuild();
                if (first && !prefs.contains("family")) chooseDevice();
            });
        }).start();
    }

    /** Fuehrt Listen zusammen und sortiert einmal; die Suche filtert danach nur noch. */
    private void rebuild() {
        if (!loaded) return;
        ArrayList<Song> all = new ArrayList<>(bundled.size() + imported.size());
        if (imported.isEmpty()) all.addAll(bundled);
        else {
            Set<String> own = new HashSet<>();
            for (Song s : imported) { own.add(s.number); all.add(s); }
            for (Song s : bundled) if (!own.contains(s.number)) all.add(s);
        }
        final int mode = sort;
        // Die mitgelieferte Liste ist bereits nach Titel sortiert.
        if (mode != 0 || !imported.isEmpty()) Collections.sort(all, (x, y) -> {
            int c = 0;
            if (mode == 1) c = x.artistKey.compareTo(y.artistKey);
            else if (mode == 2) c = Integer.compare(x.num, y.num);
            else if (mode == 3) c = Integer.compare(y.vol, x.vol);
            if (c == 0) c = x.titleKey.compareTo(y.titleKey);
            return c != 0 ? c : x.artistKey.compareTo(y.artistKey);
        });
        master = all;
        refresh();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(12), dp(8), dp(12), 0);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.addView(text(t("Karaoke Songlist", "Karaoke Songliste"), 21, TEXT, true));
        device = text("", 13, ACCENT, false);
        device.setSingleLine(true);
        device.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(device);
        names.setMinimumHeight(dp(48));
        names.setOnClickListener(v -> chooseDevice());
        top.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        TextView menu = text("\u22EE", 26, TEXT, true);
        menu.setGravity(Gravity.CENTER);
        menu.setContentDescription(t("Menu", "Menü"));
        menu.setOnClickListener(this::showMenu);
        queueChip = chip();
        queueChip.setContentDescription(t("Queue", "Warteschlange"));
        queueChip.setOnClickListener(v -> showQueue());
        top.addView(queueChip);
        top.addView(menu, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(top);

        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(round(CARD, 12));
        search = new EditText(this);
        
        search.setHintTextColor(MUTED);
        search.setTextColor(TEXT);
        search.setTextSize(17);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setBackground(null);
        search.setPadding(dp(14), dp(12), dp(4), dp(12));
        box.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView clear = text("\u2715", 18, MUTED, false);
        clear.setGravity(Gravity.CENTER);
        clear.setContentDescription(t("Clear search", "Suche löschen"));
        clear.setVisibility(View.INVISIBLE);
        clear.setOnClickListener(v -> search.setText(""));
        box.addView(clear, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = dp(6);
        root.addView(box, bp);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) {
                clear.setVisibility(e.length() > 0 ? View.VISIBLE : View.INVISIBLE);
                refresh();
                list.setSelection(0);
            }
        });

        LinearLayout fields = new LinearLayout(this);
        fields.setPadding(0, dp(8), 0, 0);
        for (int i = 0; i < 4; i++) {
            final int f = i;
            TextView c = fieldChips[i] = chip();
            c.setPadding(dp(4), 0, dp(4), 0);
            c.setSingleLine(true);
            c.setText((Song.german ? FIELDS_DE : FIELDS_EN)[i]);
            c.setOnClickListener(v -> {
                field = f;
                prefs.edit().putInt("field", f).apply();
                refresh();
                list.setSelection(0);
            });
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) fp.leftMargin = dp(6);
            fields.addView(c, fp);
        }
        root.addView(fields);

        LinearLayout chips = new LinearLayout(this);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        chips.setPadding(0, dp(8), 0, dp(8));
        favChip = chip();
        favChip.setOnClickListener(v -> { onlyFavorites = !onlyFavorites; refresh(); list.setSelection(0); });
        chips.addView(favChip);
        sortChip = chip();
        sortChip.setOnClickListener(v -> chooseSort());
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
        cp.leftMargin = dp(8);
        chips.addView(sortChip, cp);
        count = text("", 13, MUTED, false);
        count.setGravity(Gravity.END);
        chips.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(chips);

        empty = text("", 16, MUTED, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(20), dp(50), dp(20), 0);
        root.addView(empty);
        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(dp(6));
        list.setFastScrollEnabled(true);
        list.setAdapter(adapter);
        list.setOnItemLongClickListener((p, v, pos, id) -> { addToQueue(shown.get(pos)); return true; });
        empty.setOnClickListener(v -> {
            String q = search.getText().toString().trim();
            if (loaded && !q.isEmpty()) searchLyrics(q);
        });
        list.setOnItemClickListener((p, v, pos, id) -> showSong(shown.get(pos)));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        list.requestFocus();
    }

    private void refresh() {
        String q = Song.fold(search.getText().toString());
        String[] tokens = q.isEmpty() ? new String[0] : q.split(" ");
        List<Song> r = master;
        if (onlyFavorites) {
            r = new ArrayList<>();
            for (Song s : master) if (favorites.contains(s.favKey)) r.add(s);
        }
        if (tokens.length > 0) r = Song.search(r, q, tokens, field);
        shown = r;
        adapter.notifyDataSetChanged();

        for (int i = 0; i < 4; i++) {
            fieldChips[i].setTextColor(i == field ? BG : TEXT);
            fieldChips[i].setBackground(round(i == field ? ACCENT : CARD, 18));
        }
        search.setHint(field == 1 ? t("Search title", "Titel suchen") : field == 2 ? t("Search artist", "Interpret suchen")
                : field == 3 ? t("Search number", "Nummer suchen") : t("Title, artist or number", "Titel, Interpret oder Nummer"));
        device.setText(FAMILY_NAMES[family] + "  \u25BE");
        sortChip.setText(t("Sort: ", "Sortierung: ") + sorts()[sort]);
        favChip.setText((onlyFavorites ? "\u2605" : "\u2606") + t(" Favorites", " Favoriten"));
        favChip.setTextColor(onlyFavorites ? BG : TEXT);
        favChip.setBackground(round(onlyFavorites ? ACCENT : CARD, 18));
        count.setText(loaded ? r.size() + (r.size() == 1 ? " Song" : " Songs") : "");
        empty.setVisibility(r.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(!loaded ? t("Loading songs \u2026", "Songliste wird geladen \u2026")
                : onlyFavorites && tokens.length == 0 ? t("No favorites yet.\nTap the star next to a song.", "Noch keine Favoriten.\nTippe bei einem Song auf den Stern.")
                : t("No songs found.\nTap here to search the web for these lyrics.", "Kein Song gefunden.\nTippe hier, um diese Textzeile im Web zu suchen."));
    }

    private void toggleFavorite(Song s) {
        if (!favorites.remove(s.favKey)) favorites.add(s.favKey);
        prefs.edit().putStringSet("fav", new HashSet<>(favorites)).apply();
        if (onlyFavorites) refresh(); else adapter.notifyDataSetChanged();
    }

    private void showSong(Song s) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(24), dp(20), dp(8));
        TextView n = text(s.number, 60, ACCENT, true);
        n.setGravity(Gravity.CENTER);
        v.addView(n);
        TextView t = text(s.title, 21, TEXT, true);
        t.setGravity(Gravity.CENTER);
        v.addView(t);
        TextView a = text(s.artist, 16, MUTED, false);
        a.setGravity(Gravity.CENTER);
        v.addView(a);
        TextView i = text(s.volume == null ? t("From your imported list", "Aus deiner importierten Liste") : s.volume.equals("Werk") ? t("From the general Platinum list. Not available on every device.", "Aus der Platinum-Gesamtliste. Nicht auf jedem Gerät vorhanden.") : t("Requires volume ", "Benötigt Volume ") + s.volume, 13, MUTED, false);
        i.setGravity(Gravity.CENTER);
        i.setPadding(0, dp(12), 0, 0);
        v.addView(i);
        TextView yt = text("\u25B6  YouTube", 16, TEXT, true);
        yt.setGravity(Gravity.CENTER);
        yt.setBackground(round(0xFFC4302B, 12));
        yt.setOnClickListener(x -> youtube(s));
        LinearLayout.LayoutParams yp = new LinearLayout.LayoutParams(-1, dp(48));
        yp.topMargin = dp(16);
        v.addView(yt, yp);
        LinearLayout pair = new LinearLayout(this);
        TextView ly = chip();
        ly.setText(t("Lyrics", "Songtext"));
        ly.setOnClickListener(x -> web(s.title + " " + s.artist + " lyrics"));
        pair.addView(ly, new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView add = chip();
        add.setText(t("Add to queue", "In Warteschlange"));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, dp(48), 1);
        ap.leftMargin = dp(8);
        pair.addView(add, ap);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2);
        pp.topMargin = dp(8);
        v.addView(pair, pp);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scroll(v))
                .setPositiveButton(t("Close", "Schließen"), null)
                .setNeutralButton(favorites.contains(s.favKey) ? t("Remove favorite", "Favorit entfernen") : t("Add to favorites", "Als Favorit merken"),
                        (x, w) -> toggleFavorite(s))
                .create();
        add.setOnClickListener(x -> { d.dismiss(); addToQueue(s); });
        d.show();
        if (d.getWindow() != null) d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void chooseDevice() {
        new AlertDialog.Builder(this).setTitle(t("Which device do you have?", "Welches Gerät hast du?"))
                .setSingleChoiceItems(FAMILY_NAMES, family, (d, w) -> {
                    family = w;
                    prefs.edit().putInt("family", w).apply();
                    d.dismiss();
                    load(false);
                    list.setSelection(0);
                }).show();
    }

    private void chooseSort() {
        new AlertDialog.Builder(this).setTitle(t("Sort by", "Sortieren nach"))
                .setSingleChoiceItems(sorts(), sort, (d, w) -> {
                    sort = w;
                    prefs.edit().putInt("sort", w).apply();
                    d.dismiss();
                    rebuild();
                    list.setSelection(0);
                }).show();
    }

    private void showMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 7, 0, t("Find a song by lyrics", "Song über Textzeile finden"));
        m.getMenu().add(0, 1, 0, t("Choose device", "Gerät wählen"));
        m.getMenu().add(0, 2, 1, t("Import your own list (CSV)", "Eigene Liste importieren (CSV)"));
        if (!imported.isEmpty()) m.getMenu().add(0, 3, 2, t("Remove imported list", "Importierte Liste entfernen"));
        m.getMenu().add(0, 5, 3, t("Check for updates", "Nach Updates suchen"));
        m.getMenu().add(0, 6, 4, t("Sprache: Deutsch", "Language: English"));
        m.getMenu().add(0, 4, 5, "Info");
        m.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: chooseDevice(); break;
                case 7: askLyrics(); break;
                case 2: pickFile(); break;
                case 3: confirmRemoveImport(); break;
                case 5: checkUpdate(true); break;
                case 6:
                    prefs.edit().putString("lang", Song.german ? "en" : "de").apply();
                    recreate();
                    break;
                default: showInfo();
            }
            return true;
        });
        m.show();
    }

    private void showInfo() {
        String v = "";
        try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        new AlertDialog.Builder(this).setTitle("Karaoke Songlist " + v).setMessage(t(
                "Unofficial song list for Platinum Karaoke devices.\n\n"
                + "Contains the volume lists for your device (as of January 2027) and the general Platinum list, "
                + "completed with songs from a GitHub project (jimcan/platinum_karaoke_digital_songbook).\n\n"
                + "Songs with a volume only play if that volume is installed. "
                + "Songs from the general list are not available on every device.\n\n"
                + "Import your own lists as CSV or text, one song per line:\nnumber;title;artist\n\n"
                + "Searching works offline. At startup the app contacts GitHub to check for updates. YouTube and lyrics open in other apps.",
                "Inoffizielle Songliste für Platinum-Karaoke-Geräte.\n\n"
                + "Enthalten sind die Volume-Listen deines Geräts (Stand: Januar 2027) und die Platinum-Gesamtliste, "
                + "ergänzt um Songs aus einem GitHub-Projekt (jimcan/platinum_karaoke_digital_songbook).\n\n"
                + "Songs mit Volume laufen nur, wenn dieses Volume installiert ist. "
                + "Songs aus der Gesamtliste sind nicht auf jedem Gerät vorhanden.\n\n"
                + "Eigene Listen importierst du als CSV- oder Textdatei, eine Zeile pro Song:\nNummer;Titel;Interpret\n\n"
                + "Die Suche funktioniert offline. Beim Start kontaktiert die App GitHub, um nach Updates zu suchen. YouTube und Songtexte öffnen sich in anderen Apps."))
                .setPositiveButton("OK", null).show();
    }

    private void confirmRemoveImport() {
        new AlertDialog.Builder(this).setTitle(t("Remove imported list?", "Importierte Liste entfernen?"))
                .setMessage(imported.size() + t(" imported songs will be removed from the app.", " importierte Songs werden aus der App gelöscht."))
                .setNegativeButton(t("Cancel", "Abbrechen"), null)
                .setPositiveButton(t("Remove", "Entfernen"), (d, w) -> {
                    if (importFile().delete()) { imported.clear(); rebuild(); }
                    else toast(t("Could not remove the list.", "Liste konnte nicht gelöscht werden."));
                }).show();
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try { startActivityForResult(i, REQ_IMPORT); }
        catch (android.content.ActivityNotFoundException e) { toast(t("No file picker available on this device.", "Keine Dateiauswahl auf diesem Gerät vorhanden.")); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_IMPORT || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("leer");
                String text = decode(readAll(in));
                final List<Song> songs = Song.parseCsv(text);
                if (songs.isEmpty()) {
                    runOnUiThread(() -> toast(t("No songs recognized. Format: number;title;artist", "Keine Songs erkannt. Format: Nummer;Titel;Interpret")));
                    return;
                }
                try (OutputStream out = new FileOutputStream(importFile())) {
                    out.write(text.getBytes(StandardCharsets.UTF_8));
                }
                runOnUiThread(() -> {
                    imported.clear();
                    imported.addAll(songs);
                    rebuild();
                    toast(songs.size() + t(" songs imported.", " Songs importiert."));
                });
            } catch (IOException | SecurityException e) {
                runOnUiThread(() -> toast(t("Could not read the file.", "Datei konnte nicht gelesen werden.")));
            }
        }).start();
    }

    private File importFile() { return new File(getFilesDir(), "import.csv"); }

    private static String decode(byte[] b) {
        try { return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString(); }
        catch (CharacterCodingException e) { return new String(b, Charset.forName("windows-1252")); }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        for (int n; (n = in.read(buf)) > 0; ) {
            out.write(buf, 0, n);
            if (out.size() > 20_000_000) throw new IOException("zu gross");
        }
        return out.toByteArray();
    }

    private String t(String en, String de) { return Song.german ? de : en; }

    private String[] sorts() { return Song.german ? SORTS_DE : SORTS_EN; }

    private void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (android.content.ActivityNotFoundException e) { toast(t("No app can open this link.", "Keine App kann diesen Link öffnen.")); }
    }

    private void web(String q) { open("https://www.google.com/search?q=" + Uri.encode(q)); }

    private void searchLyrics(String line) { web("\"" + line.replace("\"", "") + "\" song lyrics"); }

    private View scroll(View v) {
        ScrollView s = new ScrollView(this);
        s.addView(v);
        return s;
    }

    private EditText input(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSelection(value.length());
        e.setSingleLine(true);
        return e;
    }

    private View padded(View v) {
        LinearLayout l = new LinearLayout(this);
        l.setPadding(dp(22), dp(8), dp(22), 0);
        l.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return l;
    }

    private void askLyrics() {
        final EditText e = input(t("Type a line you remember", "Textzeile eingeben"), "");
        new AlertDialog.Builder(this).setTitle(t("Find a song by lyrics", "Song über Textzeile finden"))
                .setMessage(t("Opens a web search. Then search the title here to get its number.",
                        "Öffnet eine Websuche. Suche den Titel danach hier, um die Nummer zu finden."))
                .setView(padded(e))
                .setNegativeButton(t("Cancel", "Abbrechen"), null)
                .setPositiveButton(t("Search", "Suchen"), (d, w) -> {
                    String q = e.getText().toString().trim();
                    if (!q.isEmpty()) searchLyrics(q);
                }).show();
    }

    private void updateQueue() {
        queueChip.setText(t("Queue ", "Liste ") + queue.size());
        queueChip.setTextColor(queue.isEmpty() ? TEXT : BG);
        queueChip.setBackground(round(queue.isEmpty() ? CARD : ACCENT, 18));
    }

    private void saveQueue() {
        prefs.edit().putString("queue", QueueItem.save(queue)).apply();
        updateQueue();
    }

    private void addToQueue(final Song s) {
        final EditText e = input(t("Singer (optional)", "Wer singt? (optional)"), "");
        new AlertDialog.Builder(this).setTitle(s.title)
                .setView(padded(e))
                .setNegativeButton(t("Cancel", "Abbrechen"), null)
                .setPositiveButton(t("Add to queue", "In Warteschlange"), (d, w) -> {
                    queue.add(new QueueItem(s.number, s.title, s.artist, e.getText().toString().trim()));
                    saveQueue();
                    toast(t("Added at position ", "Hinzugefügt auf Platz ") + queue.size());
                }).show();
    }

    private void showQueue() {
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(t("Queue", "Warteschlange")).setPositiveButton(t("Close", "Schließen"), null);
        if (queue.isEmpty()) {
            b.setMessage(t("The queue is empty.\nLong-press a song to add it.",
                    "Die Warteschlange ist leer.\nHalte einen Song gedrückt, um ihn hinzuzufügen.")).show();
            return;
        }
        String[] rows = new String[queue.size()];
        for (int i = 0; i < rows.length; i++) {
            QueueItem q = queue.get(i);
            rows[i] = q.number + "  " + q.title + (q.singer.isEmpty() ? "" : "\n" + q.singer);
        }
        b.setItems(rows, (d, i) -> queueActions(queue.get(i)))
                .setNeutralButton(t("Clear all", "Alle löschen"), (d, w) -> confirmClearQueue())
                .setNegativeButton(t("Start next", "Nächster Song"), (d, w) -> playNext()).show();
    }

    /** Zeigt die Nummer des ersten Songs gross an; er verlaesst die Liste erst mit "Done". */
    private void playNext() {
        if (queue.isEmpty()) return;
        final QueueItem q = queue.get(0);
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(24), dp(20), dp(8));
        String[] lines = {q.singer, q.number, q.title, q.artist};
        int[] sizes = {22, 60, 21, 16}, colors = {TEXT, ACCENT, TEXT, MUTED};
        for (int i = 0; i < 4; i++) {
            if (lines[i].isEmpty()) continue;
            TextView x = text(lines[i], sizes[i], colors[i], i < 3);
            x.setGravity(Gravity.CENTER);
            v.addView(x);
        }
        AlertDialog d = new AlertDialog.Builder(this).setView(scroll(v))
                .setNegativeButton(t("Back", "Zurück"), (x, w) -> showQueue())
                .setPositiveButton(t("Done, next", "Fertig, weiter"), (x, w) -> {
                    queue.remove(q);
                    saveQueue();
                    if (queue.isEmpty()) toast(t("The queue is finished.", "Die Warteschlange ist fertig."));
                    else playNext();
                }).create();
        d.show();
        if (d.getWindow() != null) d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void queueActions(final QueueItem q) {
        String[] a = {t("Move to top", "Ganz nach oben"), t("Move up", "Nach oben"),
                t("Move down", "Nach unten"), t("Remove", "Entfernen")};
        new AlertDialog.Builder(this).setTitle(q.number + "  " + q.title).setItems(a, (d, w) -> {
            int i = queue.indexOf(q);
            if (i < 0) return;
            queue.remove(i);
            if (w == 0) queue.add(0, q);
            else if (w == 1) queue.add(Math.max(0, i - 1), q);
            else if (w == 2) queue.add(Math.min(queue.size(), i + 1), q);
            saveQueue();
            showQueue();
        }).show();
    }

    private void confirmClearQueue() {
        new AlertDialog.Builder(this).setTitle(t("Clear the queue?", "Warteschlange leeren?"))
                .setNegativeButton(t("Cancel", "Abbrechen"), null)
                .setPositiveButton(t("Clear all", "Alle löschen"), (d, w) -> { queue.clear(); saveQueue(); }).show();
    }

    private void youtube(Song s) {
        open("https://www.youtube.com/results?search_query=" + Uri.encode(s.title + " " + s.artist));
    }

    /** Fragt das neueste GitHub-Release ab; beim Start ohne Meldung, wenn nichts neu oder kein Netz da ist. */
    private void checkUpdate(final boolean manual) {
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("https://api.github.com/repos/" + REPO + "/releases/latest").openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setRequestProperty("User-Agent", "karaoke-songlist");
                if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
                JSONObject j = new JSONObject(new String(readAll(c.getInputStream()), StandardCharsets.UTF_8));
                final String tag = j.getString("tag_name");
                String link = "https://github.com/" + REPO + "/releases/latest";
                JSONArray files = j.optJSONArray("assets");
                for (int i = 0; files != null && i < files.length(); i++) {
                    String u = files.getJSONObject(i).optString("browser_download_url");
                    if (u.startsWith("https://github.com/" + REPO + "/") && u.endsWith(".apk")) link = u;
                }
                final String url = link, mine = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                final boolean newer = Version.newer(tag, mine);
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    if (newer && (manual || !tag.equals(prefs.getString("skip", "")))) {
                        new AlertDialog.Builder(this).setTitle(t("Update available", "Update verfügbar"))
                                .setMessage(t("Version " + tag + " is available. You have " + mine + ".",
                                        "Version " + tag + " ist verfügbar. Du hast " + mine + "."))
                                .setPositiveButton(t("Download", "Herunterladen"), (d, w) -> open(url))
                                .setNegativeButton(t("Later", "Später"), null)
                                .setNeutralButton(t("Skip version", "Überspringen"),
                                        (d, w) -> prefs.edit().putString("skip", tag).apply()).show();
                    } else if (manual) toast(t("You have the latest version.", "Du hast die neueste Version."));
                });
            } catch (Exception e) {
                if (manual) runOnUiThread(() -> toast(t("Could not check for updates.", "Updateprüfung fehlgeschlagen.")));
            } finally { if (c != null) c.disconnect(); }
        }).start();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView chip() {
        TextView t = text("", 14, TEXT, false);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(40));
        t.setPadding(dp(13), 0, dp(13), 0);
        t.setBackground(round(CARD, 18));
        return t;
    }

    private GradientDrawable round(int color, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    private final class SongAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int p) { return shown.get(p); }
        @Override public long getItemId(int p) { return p; }

        @Override
        public View getView(int pos, View old, ViewGroup parent) {
            LinearLayout row = (LinearLayout) old;
            if (row == null) {
                row = new LinearLayout(MainActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackground(round(CARD, 10));
                row.setPadding(dp(12), dp(6), 0, dp(6));
                row.setMinimumHeight(dp(62));
                row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                TextView n = text("", 20, ACCENT, true);
                n.setMinWidth(dp(76));
                row.addView(n);
                LinearLayout mid = new LinearLayout(MainActivity.this);
                mid.setOrientation(LinearLayout.VERTICAL);
                TextView t = text("", 16, TEXT, true);
                t.setMaxLines(2);
                t.setEllipsize(TextUtils.TruncateAt.END);
                mid.addView(t);
                TextView a = text("", 13, MUTED, false);
                a.setSingleLine(true);
                a.setEllipsize(TextUtils.TruncateAt.END);
                mid.addView(a);
                row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
                ImageView yt = new ImageView(MainActivity.this);
                yt.setImageResource(R.drawable.ic_youtube);
                yt.setScaleType(ImageView.ScaleType.CENTER);
                yt.setContentDescription("YouTube");
                yt.setOnClickListener(v -> youtube((Song) v.getTag()));
                row.addView(yt, new LinearLayout.LayoutParams(dp(44), dp(48)));
                TextView star = text("", 24, ACCENT, false);
                star.setGravity(Gravity.CENTER);
                star.setOnClickListener(v -> toggleFavorite((Song) v.getTag()));
                row.addView(star, new LinearLayout.LayoutParams(dp(46), dp(48)));
            }
            final Song s = shown.get(pos);
            ((TextView) row.getChildAt(0)).setText(s.number);
            LinearLayout mid = (LinearLayout) row.getChildAt(1);
            ((TextView) mid.getChildAt(0)).setText(s.title);
            ((TextView) mid.getChildAt(1)).setText(s.subtitle);
            TextView star = (TextView) row.getChildAt(3);
            boolean fav = favorites.contains(s.favKey);
            star.setText(fav ? "\u2605" : "\u2606");
            star.setContentDescription(fav ? t("Remove favorite", "Favorit entfernen") : t("Add to favorites", "Als Favorit merken"));
            star.setTag(s);
            row.getChildAt(2).setTag(s);
            return row;
        }
    }
}
