package com.songliste.platinum;

final class Version {
    /** Vergleicht z. B. "v1.10" mit "1.9" Zahl fuer Zahl. */
    static boolean newer(String remote, String local) {
        String[] a = remote.replaceAll("[^0-9.]", "").split("\\."), b = local.replaceAll("[^0-9.]", "").split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length && !a[i].isEmpty() ? Integer.parseInt(a[i]) : 0;
            int y = i < b.length && !b[i].isEmpty() ? Integer.parseInt(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }
}
