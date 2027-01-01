package com.songliste.platinum;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class Song {
    static boolean german;

    final String number, title, artist, titleKey, artistKey;
    /** Benoetigtes Volume; null bei importierten Songs. */
    final String volume;
    /** Zweite Zeile und Favoriten-Schluessel, einmal erzeugt, damit beim Scrollen nichts neu gebaut wird. */
    final String subtitle, favKey;
    final int num, vol;

    Song(String number, String title, String artist, String volume, String titleKey, String artistKey) {
        this.number = number;
        this.title = title;
        this.artist = artist;
        this.volume = volume;
        this.titleKey = titleKey;
        this.artistKey = artistKey;
        num = Integer.parseInt(number);
        int v = 0;
        if (volume != null) {
            int cur = 0;
            for (int i = 0; i < volume.length(); i++) {
                char c = volume.charAt(i);
                cur = c >= '0' && c <= '9' ? cur * 10 + c - '0' : 0;
                v = Math.max(v, cur);
            }
        }
        vol = v;
        String tag = volume == null ? german ? "eigene Liste" : "your list" : volume.equals("Werk") ? german ? "Gesamtliste" : "general list" : "Vol. " + volume;
        subtitle = artist.isEmpty() ? tag : artist + "  \u00B7  " + tag;
        favKey = number + "|" + titleKey;
    }

    /** Eine Zeile der mitgelieferten Liste; Suchschluessel sind schon beim Bauen berechnet. */
    static Song fromAsset(String line) {
        int a = line.indexOf('\t'), b = line.indexOf('\t', a + 1), c = line.indexOf('\t', b + 1),
                d = line.indexOf('\t', c + 1), e = line.indexOf('\t', d + 1);
        if (e < 0) return null;
        return new Song(line.substring(0, a), line.substring(a + 1, b), line.substring(b + 1, c),
                line.substring(c + 1, d), line.substring(d + 1, e), line.substring(e + 1));
    }

    /**
     * Trefferguete, 0 = beste, -1 = kein Treffer. Der Titel zaehlt mehr als der Interpret.
     * field: 0 alles, 1 Titel, 2 Interpret, 3 Nummer
     */
    private int rank(String q, String[] tokens, int field) {
        if (field == 3 || field == 0) {
            if (tokens.length == 1 && startsWithNumber(q) && isNumber(q)) {
                if (num == parse(q)) return 0;
                if (field == 3) return 1;
            } else if (field == 3) return -1;
        }
        if (field != 2) {
            int r = rankText(titleKey, q, tokens);
            if (r >= 0) return 1 + r;
            if (field == 1) return -1;
        }
        int r = rankText(artistKey, q, tokens);
        if (r >= 0) return 6 + r;
        if (field == 2) return -1;
        for (String t : tokens) {
            if (!titleKey.contains(t) && !artistKey.contains(t) && !startsWithNumber(t)) return -1;
        }
        return 11;
    }

    /** 0 gleich, 1 beginnt mit ganzem Wort, 2 beginnt mit, 3 Wortanfang im Text, 4 alle Woerter irgendwo enthalten. */
    private static int rankText(String text, String q, String[] tokens) {
        int i = text.indexOf(q);
        if (i == 0) return text.length() == q.length() ? 0 : text.charAt(q.length()) == ' ' ? 1 : 2;
        while (i > 0) {
            if (text.charAt(i - 1) == ' ') return 3;
            i = text.indexOf(q, i + 1);
        }
        for (String t : tokens) if (!text.contains(t)) return -1;
        return 4;
    }

    /** Filtert und ordnet nach Trefferguete; innerhalb einer Stufe bleibt die gewaehlte Sortierung. */
    static List<Song> search(List<Song> songs, String q, String[] tokens, int field) {
        List<List<Song>> levels = new ArrayList<>();
        for (int i = 0; i < 12; i++) levels.add(new ArrayList<Song>());
        for (Song s : songs) {
            int r = s.rank(q, tokens, field);
            if (r >= 0) levels.get(r).add(s);
        }
        List<Song> out = new ArrayList<>();
        for (List<Song> l : levels) out.addAll(l);
        return out;
    }

    private static boolean isNumber(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) < '0' || s.charAt(i) > '9') return false;
        return s.length() > 0 && s.length() < 9;
    }

    private static int parse(String s) { return Integer.parseInt(s); }

    /** "0513" im Songbuch und "513" sind dieselbe Nummer. */
    private boolean startsWithNumber(String t) {
        int i = 0;
        while (i < t.length() - 1 && t.charAt(i) == '0') i++;
        return number.startsWith(i == 0 ? t : t.substring(i));
    }

    static String fold(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replaceAll("['\u2019`]", "")
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** Liest Zeilen "Nummer;Titel;Interpret" (Trenner: Tab, Semikolon oder Komma). */
    static List<Song> parseCsv(String text) {
        List<Song> out = new ArrayList<>();
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        for (String line : text.split("\\r?\\n|\\r")) {
            if (line.trim().isEmpty()) continue;
            char sep = line.indexOf('\t') >= 0 ? '\t' : line.indexOf(';') >= 0 ? ';' : ',';
            List<String> f = split(line, sep);
            if (f.size() < 2 || !f.get(0).matches("\\d{1,8}") || f.get(1).isEmpty()) continue;
            String artist = f.size() > 2 ? f.get(2) : "";
            out.add(new Song(f.get(0), f.get(1), artist, null, fold(f.get(1)), fold(artist)));
        }
        return out;
    }

    private static List<String> split(String line, char sep) {
        List<String> f = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"' && (q || b.toString().trim().isEmpty())) {
                if (q && i + 1 < line.length() && line.charAt(i + 1) == '"') { b.append('"'); i++; }
                else q = !q;
            } else if (c == sep && !q) {
                f.add(b.toString().trim());
                b.setLength(0);
            } else b.append(c == '\t' ? ' ' : c);
        }
        f.add(b.toString().trim());
        return f;
    }
}
