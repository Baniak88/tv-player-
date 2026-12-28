package pl.tvplayer;

import android.content.Context;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Description, year and wide picture of the title resting in the showcase: one request at a time, remembered on the device. */
final class TvFacts {
    record Facts(String plot,String cover,String backdrop,String year,String rating,String genre,long duration) {
        static final Facts NONE=new Facts("","","","","","",0);
        /** "2026  ·  1 godz. 55 min  ·  ★ 7.8  ·  Dramat, Thriller" */
        String line(boolean length) {
            List<String> parts=new ArrayList<>(); String score=score(); if(!year.isEmpty()) parts.add(year.length()>4?year.substring(0,4):year); if(length && duration>=60) parts.add(length(duration)); if(!score.isEmpty()) parts.add("★ "+score);
            if(!genre.isEmpty()) { String[] names=genre.split("\\s*[,/]\\s*"); parts.add(names.length>1?names[0]+", "+names[1]:names[0]); } return String.join("  ·  ",parts);
        }
        private String score() { try { double value=Double.parseDouble(rating.replace(',','.')); return value>0?String.format(Locale.ROOT,"%.1f",value):""; } catch(NumberFormatException none) { return ""; } }
    }
    static String length(long seconds) { long minutes=Math.max(1,(seconds+59)/60); return minutes<60?minutes+" min":minutes/60+" godz."+(minutes%60==0?"":" "+minutes%60+" min"); }
    private final Map<String,Facts> known=new LinkedHashMap<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor(task -> { Thread thread=new Thread(task,"tv-facts"); thread.setPriority(Thread.MIN_PRIORITY); return thread; });
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private final MovieRepository movies; private final MetadataCache disk; private final SourceClient source=new SourceClient();
    private volatile int turn;
    TvFacts(Context context) { movies=new MovieRepository(context.getApplicationContext()); disk=new MetadataCache(context.getApplicationContext(),"facts-v1",160); }
    static boolean describable(Channel channel) { return channel.kind().equals("movie") || channel.kind().equals("series") && channel.url().startsWith("http"); }
    /** What is known without asking anyone; null when nothing is. */
    Facts peek(Channel channel) { return known.get(channel.url()); }
    void cancel() { turn++; }
    void request(Channel channel,Consumer<Facts> ready) {
        final int mine=++turn; if(worker.isShutdown()) return;
        worker.execute(() -> {
            if(mine!=turn) return; Facts result=null; MetadataCache.Hit<Facts> saved=disk.read("facts:"+channel.url(),Facts.class);
            if(saved!=null && saved.value().plot()!=null) result=saved.value();
            else try {
                if(channel.kind().equals("movie")) { MovieDetails d=movies.load(channel); result=new Facts(d.overview(),d.cover(),d.backdrop(),d.year(),d.rating(),d.genre(),d.durationSeconds()); }
                else { SeriesDetails d=source.seriesDetails(channel); result=new Facts(d.overview(),d.cover(),d.backdrop(),d.year(),d.rating(),d.genre(),0); }
                disk.write("facts:"+channel.url(),result);
            } catch(Exception unavailable) { /* The card keeps its poster and title. */ }
            final Facts facts=result==null?Facts.NONE:result; ui.post(() -> { known.put(channel.url(),facts); while(known.size()>200) known.remove(known.keySet().iterator().next()); if(mine==turn) ready.accept(facts); });
        });
    }
    void close() { turn++; movies.cancel(); source.cancel(); worker.shutdownNow(); }
}
