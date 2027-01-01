package com.songliste.platinum;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

/** Ein Eintrag der Warteschlange; eigenstaendig, damit er einen Geraetewechsel uebersteht. */
final class QueueItem {
    final String number, title, artist, singer;

    QueueItem(String number, String title, String artist, String singer) {
        this.number = number;
        this.title = title;
        this.artist = artist;
        this.singer = singer;
    }

    static String save(List<QueueItem> items) {
        JSONArray all = new JSONArray();
        for (QueueItem q : items) all.put(new JSONArray().put(q.number).put(q.title).put(q.artist).put(q.singer));
        return all.toString();
    }

    static List<QueueItem> load(String json) {
        List<QueueItem> out = new ArrayList<>();
        try {
            JSONArray all = new JSONArray(json);
            for (int i = 0; i < all.length(); i++) {
                JSONArray q = all.getJSONArray(i);
                out.add(new QueueItem(q.getString(0), q.getString(1), q.getString(2), q.getString(3)));
            }
        } catch (JSONException e) {
            out.clear();
        }
        return out;
    }
}
