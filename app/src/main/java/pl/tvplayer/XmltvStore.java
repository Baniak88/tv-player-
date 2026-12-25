package pl.tvplayer;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
import okhttp3.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

final class XmltvStore extends SQLiteOpenHelper {
    /** Large national feeds (100 MB+ after gzip) take longer than 3 minutes to stream into SQLite on a Fire Stick; the read timeout still catches stalls. */
    private final OkHttpClient client=new OkHttpClient.Builder().connectionPool(SourceClient.TRANSPORT_POOL).connectTimeout(12,TimeUnit.SECONDS).readTimeout(30,TimeUnit.SECONDS).callTimeout(12,TimeUnit.MINUTES).build();
    private final Map<String,java.util.concurrent.locks.ReentrantLock> locks=new HashMap<>();
    /** Raised instead of blocking a list worker while another thread downloads the same feed. */
    static final class Pending extends IOException { Pending() { super("Pobieranie programu XMLTV w toku…"); } }
    private volatile Runnable updated=() -> {};
    void onUpdated(Runnable listener) { updated=listener==null?() -> {}:listener; }
    private final java.util.concurrent.atomic.AtomicInteger generation=new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.ExecutorService refreshWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Set<String> refreshing=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Map<String,Long> failures=new java.util.concurrent.ConcurrentHashMap<>();
    private volatile boolean backgroundPaused;
    XmltvStore(Context context) { super(context,"epg-cache.db",null,1); setWriteAheadLoggingEnabled(true); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE feeds (source TEXT PRIMARY KEY, updated INTEGER)");
        db.execSQL("CREATE TABLE stations (source TEXT, id TEXT, name TEXT)");
        db.execSQL("CREATE INDEX station_names ON stations(source,name)");
        db.execSQL("CREATE TABLE programs (source TEXT, channel TEXT, start INTEGER, end INTEGER, title TEXT, description TEXT)");
        db.execSQL("CREATE INDEX schedule ON programs(source,channel COLLATE NOCASE,start)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) {}
    static String normalize(String input) {
        String s=java.text.Normalizer.normalize(input==null?"":input,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replace('ł','l');
        s=s.replaceAll("\\([^)]*\\)|\\[[^]]*\\]"," ").trim(); // "(NA)", "[HD]" and similar provider tags
        s=s.replaceFirst("^[|\\s]*(?:(?:pl|pol|uk|us|de|fr|it|es|cz|sk)[|\\s:_-]+)?(?:vip[|\\s:_-]+)?","");
        s=s.replaceAll("(?:[\\s|_-]+(?:raw|fhd|hd|uhd|4k|hevc|h265))+$","");
        return s.replaceAll("[^\\p{L}\\p{N}]","");
    }
    private String key(HttpUrl url) {
        try { byte[] data=MessageDigest.getInstance("SHA-256").digest(url.toString().getBytes(StandardCharsets.UTF_8)); StringBuilder result=new StringBuilder(); for(byte b:data) result.append(String.format(Locale.ROOT,"%02x",b&255)); return result.toString(); }
        catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    void cancelDownloads() { generation.incrementAndGet(); client.dispatcher().cancelAll(); failures.clear(); }
    /** During playback only stale-but-usable feeds wait; a feed with no current programme is still fetched, and running downloads continue. */
    void pauseBackground(boolean paused) { backgroundPaused=paused; }
    List<Guide.Program> cached(Channel channel,HttpUrl url) { return read(channel,key(url)); }
    List<Guide.Program> load(Channel channel,HttpUrl url) throws IOException {
        return load(channel,url,false);
    }
    List<Guide.Program> load(Channel channel,HttpUrl url,boolean interactive) throws IOException {
        int started=generation.get(); String source=key(url); java.util.concurrent.locks.ReentrantLock lock;
        synchronized(locks) { lock=locks.computeIfAbsent(source,k -> new java.util.concurrent.locks.ReentrantLock()); }
        List<Guide.Program> saved=read(channel,source);
        if(saved.stream().anyMatch(p -> p.end()>System.currentTimeMillis()/1000)) {
            if(!backgroundPaused && !fresh(source) && System.currentTimeMillis()>=failures.getOrDefault(source,0L) && refreshing.add(source)) refreshWorker.execute(() -> {
                lock.lock();
                try { refresh(source,url,channel.timezone(),false); failures.remove(source); }
                catch(IOException | RuntimeException ignored) { if(started==generation.get()) failures.put(source,System.currentTimeMillis()+60000); }
                finally { lock.unlock(); refreshing.remove(source); }
            });
            return saved;
        }
        if(fresh(source)) return saved; // Downloaded within the hour: this channel simply is not in the feed.
        // List rows never queue behind a long download of the same feed; they are re-requested once it is stored.
        if(interactive) { try { lock.lockInterruptibly(); } catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new java.io.InterruptedIOException("Pobieranie anulowane."); } }
        else if(!lock.tryLock()) throw new Pending();
        try {
            if(System.currentTimeMillis()<failures.getOrDefault(source,0L)) throw new IOException("Źródło XMLTV jest chwilowo niedostępne.");
            try { refresh(source,url,channel.timezone(),interactive); failures.remove(source); }
            catch(IOException e) { if(started==generation.get()) failures.put(source,System.currentTimeMillis()+60000); throw e; }
        } finally { lock.unlock(); }
        return read(channel,source);
    }
    /** Why a feed gave nothing for this channel, in plain words, for the EPG error dialog. */
    String describe(Channel channel,HttpUrl url) {
        String source=key(url); SQLiteDatabase db=getReadableDatabase(); int stations=0;
        try(Cursor cursor=db.rawQuery("SELECT COUNT(DISTINCT id) FROM stations WHERE source=?",new String[]{source})) { if(cursor.moveToFirst()) stations=cursor.getInt(0); }
        if(stations==0) return "plik pobrany, ale nie zawiera kanałów z aktualnym programem.";
        return "plik ma "+Ui.counted(stations,"kanał","kanały","kanałów")+", ale żaden nie pasuje do „"+channel.name()+"” (szukano: "+(channel.epgId().isEmpty()?"":"ID „"+channel.epgId()+"”, ")+"nazwa „"+normalize(channel.name())+"”).";
    }
    private boolean fresh(String source) {
        try(Cursor cursor=getReadableDatabase().rawQuery("SELECT updated FROM feeds WHERE source=?",new String[]{source})) { return cursor.moveToFirst() && System.currentTimeMillis()/1000-cursor.getLong(0)<3600; }
    }
    private List<Guide.Program> read(Channel channel,String source) {
        SQLiteDatabase db=getReadableDatabase(); String id=channel.epgId().trim();
        if(id.isEmpty() || !hasPrograms(db,source,id)) {
            String found="";
            if(!id.isEmpty()) {
                found=station(db,source,id);
                // tvg-id "TVP1.pl" against a feed whose ids or names omit the country suffix, and the reverse.
                String bare=id.replaceFirst("(?i)\\.[a-z]{2,3}$","");
                if(found.isEmpty() && !bare.equals(id)) found=hasPrograms(db,source,bare)?bare:station(db,source,bare);
            }
            if(found.isEmpty()) found=station(db,source,channel.name());
            id=found;
        }
        if(id.isEmpty()) return new ArrayList<>();
        List<Guide.Program> result=new ArrayList<>();
        DateTimeFormatter server=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(Guide.zone(channel.timezone()));
        try(Cursor cursor=db.rawQuery("SELECT title,description,start,end FROM programs WHERE source=? AND channel=? COLLATE NOCASE AND end>start ORDER BY start LIMIT 500",new String[]{source,id})) {
            while(cursor.moveToNext()) result.add(new Guide.Program(cursor.getString(0),cursor.getString(1),cursor.getLong(2),cursor.getLong(3),server.format(Instant.ofEpochSecond(cursor.getLong(2)))));
        }
        return result;
    }
    private boolean hasPrograms(SQLiteDatabase db,String source,String id) {
        try(Cursor cursor=db.rawQuery("SELECT 1 FROM programs WHERE source=? AND channel=? COLLATE NOCASE LIMIT 1",new String[]{source,id})) { return cursor.moveToFirst(); }
    }
    /** Station whose display name matches; among several (e.g. "TVP 1" and "TVP 1 HD") the first one that actually has a schedule. */
    private String station(SQLiteDatabase db,String source,String name) {
        String normalized=normalize(name); if(normalized.isEmpty()) return "";
        List<String> candidates=new ArrayList<>();
        try(Cursor cursor=db.rawQuery("SELECT DISTINCT id FROM stations WHERE source=? AND name=? LIMIT 16",new String[]{source,normalized})) {
            while(cursor.moveToNext()) candidates.add(cursor.getString(0));
        }
        for(String id:candidates) if(hasPrograms(db,source,id)) return id;
        return "";
    }
    private void refresh(String source,HttpUrl url,String timezone) throws IOException {
        refresh(source,url,timezone,false);
    }
    private void refresh(String source,HttpUrl url,String timezone,boolean interactive) throws IOException {
        SQLiteDatabase db=getWritableDatabase(); long now=System.currentTimeMillis()/1000;
        try(Cursor cursor=db.rawQuery("SELECT updated FROM feeds WHERE source=?",new String[]{source})) { if(cursor.moveToFirst() && now-cursor.getLong(0)<3600) return; }
        Response first=client.newCall(new Request.Builder().url(url).header("User-Agent",SourceClient.agent(url)).build()).execute();
        if(!first.isSuccessful() && SourceClient.blockedAgent(first.code()) && SourceClient.agent(url).equals(SourceClient.AGENT)) {
            // Some panels only serve xmltv.php to known players; retry once and remember the host.
            first.close(); first=client.newCall(new Request.Builder().url(url).header("User-Agent",SourceClient.PLAYER_AGENT).build()).execute();
            if(first.isSuccessful()) SourceClient.preferPlayerAgent(url);
        }
        try(Response response=first) {
            if(!response.isSuccessful() || response.body()==null) throw new IOException("Nie udało się pobrać XMLTV (HTTP "+response.code()+").");
            try(PushbackInputStream input=new PushbackInputStream(new BufferedInputStream(response.body().byteStream(),65536),2)) {
                int a=input.read(),b=input.read(); if(b>=0) input.unread(b); if(a>=0) input.unread(a);
                InputStream xml=a==31 && b==139?new GZIPInputStream(input,65536):input;
                db.beginTransaction();
                try {
                    db.delete("programs","source=?",new String[]{source}); db.delete("stations","source=?",new String[]{source});
                    SQLiteStatement station=db.compileStatement("INSERT INTO stations(source,id,name) VALUES(?,?,?)");
                    SQLiteStatement program=db.compileStatement("INSERT INTO programs(source,channel,start,end,title,description) VALUES(?,?,?,?,?,?)");
                    Set<String> identifiers=new HashSet<>();
                    try {
                        XmltvParser.parse(xml,timezone,new XmltvParser.Sink() {
                            public void channel(String id,String name) {
                                station.clearBindings(); station.bindString(1,source); station.bindString(2,id); station.bindString(3,normalize(name)); station.executeInsert();
                            }
                            public void program(String id,String title,String description,long start,long end) {
                                if(start<now-86400 || start>now+3*86400) return;
                                if(identifiers.add(id)) channel(id,id.replaceFirst("(?i)\\.[a-z]{2,3}$",""));
                                program.clearBindings(); program.bindString(1,source); program.bindString(2,id); program.bindLong(3,start); program.bindLong(4,end);
                                program.bindString(5,title); program.bindString(6,description); program.executeInsert();
                            }
                        });
                    } finally { station.close(); program.close(); }
                    db.execSQL("UPDATE programs SET end=(SELECT MIN(p.start) FROM programs p WHERE p.source=programs.source AND p.channel=programs.channel COLLATE NOCASE AND p.start>programs.start) WHERE source=? AND end<=start",new Object[]{source});
                    for(String table:new String[]{"programs","stations"}) db.execSQL("DELETE FROM "+table+" WHERE source IN (SELECT source FROM feeds WHERE updated<? AND source<>?)",new Object[]{now-86400,source});
                    db.execSQL("DELETE FROM feeds WHERE updated<? AND source<>?",new Object[]{now-86400,source});
                    db.execSQL("INSERT OR REPLACE INTO feeds(source,updated) VALUES(?,?)",new Object[]{source,now}); db.setTransactionSuccessful();
                } finally { db.endTransaction(); }
                try { updated.run(); } catch(RuntimeException ignored) {}
            }
        } catch(RuntimeException e) { throw new IOException("Nie można zapisać programu XMLTV.",e); }
    }
}

