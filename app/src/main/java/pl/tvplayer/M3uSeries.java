package pl.tvplayer;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import okhttp3.HttpUrl;

/**
 * Series for M3U sources. Many Xtream panels generate get.php playlists with live channels and films only;
 * their series exist solely in the panel API (get_series), which is what other IPTV players read as well.
 */
final class M3uSeries {
    private static final Pattern EPISODE = Pattern.compile(
            "(?i)(?<![a-z0-9])(?:s\\s*\\d{1,3}[ ._-]*e\\s*\\d{1,4}|\\d{1,2}x\\d{1,3})(?![a-z0-9])");
    private static final Pattern SERIES_GROUP = Pattern.compile("(?i)\\b(?:series|seriale|seriali)\\b");
    /** Human-readable outcome of the last load/series check, shown in the status line so problems are visible on the TV. */
    static volatile String report = "";
    private M3uSeries() { }

    /** Downloads the playlist and, for panel playlists, uses the panel's series when they are fuller than the playlist's. */
    static List<Channel> load(SourceClient source, String address, Consumer<String> progress) throws java.io.IOException {
        // The panel's series catalogue downloads at the same time as the playlist instead of after it.
        java.util.concurrent.FutureTask<List<Channel>> panelTask = new java.util.concurrent.FutureTask<>(() -> panelSeries(source, address, progress));
        Thread panelThread = new Thread(panelTask, "m3u-series"); panelThread.setDaemon(true); panelThread.start();
        List<Channel> items;
        try { items = new java.util.ArrayList<>(source.m3u(address)); }
        catch (java.io.IOException | RuntimeException failure) { panelThread.interrupt(); throw failure; }
        for (int i = 0; i < items.size(); i++) {
            Channel item = items.get(i);
            // "S01E02" titles inside a "Series" bouquet are episodes even when the address looks like a film.
            if (!item.section().equals("series") && item.epgId().isEmpty() && SERIES_GROUP.matcher(item.group()).find() && EPISODE.matcher(item.name()).find()) {
                HttpUrl url = HttpUrl.parse(item.url());
                if (url != null && !url.encodedPath().toLowerCase(Locale.ROOT).contains("/live/")) {
                    item = new Channel(item.name(), item.url(), item.group(), item.epgId(), "episode", item.guideUrl(), item.archiveDays(), item.timezone(), item.bouquetOrder(), item.logo(), item.added());
                    items.set(i, item);
                }
            }
        }
        int tv = 0, movies = 0, own = 0; for (Channel c : items) { if (c.section().equals("tv")) tv++; else if (c.section().equals("movie")) movies++; else own++; }
        List<Channel> panel;
        try { panel = panelTask.get(); }
        catch (InterruptedException interrupted) { panelThread.interrupt(); Thread.currentThread().interrupt(); throw new java.io.InterruptedIOException("Pobieranie anulowane."); }
        catch (java.util.concurrent.ExecutionException impossible) { panel = Collections.emptyList(); } // panelSeries never throws
        List<Channel> result = preferFuller(items, panel);
        int series = 0; for (Channel c : result) if (c.section().equals("series")) series++;
        report = "Lista: " + Ui.counted(tv,"kanał","kanały","kanałów")+" · " + Ui.counted(movies,"film","filmy","filmów")+" · seriale: " + Ui.count(series) + (result == items ? " (z listy M3U)" : " (z panelu, lista miała " + Ui.count(own) + ")") + (panelError.isEmpty() ? "" : " · panel: " + panelError);
        return result;
    }
    /** Why the last panel series request returned nothing (empty when it succeeded). */
    static volatile String panelError = "";

    /**
     * Keeps whichever series catalogue is fuller: the playlist's own (it may carry just a stray title or two)
     * or the panel's. Other sections are never touched.
     */
    static List<Channel> preferFuller(List<Channel> items, List<Channel> panel) {
        if (panel.isEmpty() || groups(panel) <= groups(items) && titles(panel) <= titles(items)) return items;
        List<Channel> result = new java.util.ArrayList<>(items.size() + panel.size());
        for (Channel item : items) if (!item.section().equals("series")) result.add(item);
        result.addAll(panel); return result;
    }
    /** Number of series categories in a list (only its series entries count). */
    static int groups(List<Channel> items) { java.util.Set<String> names = new java.util.HashSet<>(); for (Channel c : items) if (c.section().equals("series")) names.add(c.group()); return names.size(); }
    private static int titles(List<Channel> items) { int count = 0; for (Channel c : items) if (c.section().equals("series")) count++; return count; }

    /** The series catalogue of the panel behind a get.php playlist; empty for plain playlists or when the panel refuses. */
    static List<Channel> panelSeries(SourceClient source, String address, Consumer<String> progress) {
        try {
            HttpUrl playlist = SourceClient.validate(address);
            panelError = "";
            if (playlist.pathSize() == 0 || !playlist.pathSegments().get(playlist.pathSize() - 1).equalsIgnoreCase("get.php")) { panelError = "adres listy nie jest z panelu Xtream (get.php)"; return Collections.emptyList(); }
            String user = playlist.queryParameter("username"), password = playlist.queryParameter("password");
            if (user == null || user.isEmpty() || password == null || password.isEmpty()) { panelError = "brak loginu/hasła w adresie listy"; return Collections.emptyList(); }
            HttpUrl panel = playlist.newBuilder().query(null).fragment(null).removePathSegment(playlist.pathSize() - 1).build();
            List<Channel> series = source.xtreamSection(panel.toString(), user, password, "series", progress);
            if (series.isEmpty()) panelError = "panel nie ma seriali";
            return series;
        } catch (Exception unavailable) {
            panelError = unavailable.getMessage() == null ? unavailable.getClass().getSimpleName() : unavailable.getMessage();
            return Collections.emptyList(); // the playlist stays usable without its optional series catalogue
        }
    }
}
