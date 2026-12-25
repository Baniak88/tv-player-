package pl.tvplayer;

import android.content.Context;
import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * One film or episode downloaded to the cache while it is watched, over a single connection that is never left idle.
 *
 * Providers that allow one connection per account kept counting a connection after it was closed and refused every new
 * one with HTTP 458 for minutes. A pause left the connection without reading until the server dropped it, and seeking
 * opened a new one; both ended in that refusal. Here one background connection keeps downloading ahead of the player
 * (slowly while far ahead or paused, so the server always sees it active), the player reads the downloaded bytes, and
 * pausing, resuming and seeking inside the downloaded part need no new connection at all. Only a seek before the
 * downloaded part, or far beyond it, opens a new connection (the previous one is closed first).
 */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class VodStreamBuffer {
    /** Download at full speed until this far ahead of the player, then keep the connection alive with a trickle. */
    static final long AHEAD_BYTES=256L*1024*1024;
    /** A seek up to this far past the downloaded part waits for the download instead of opening a new connection. */
    static final long WAIT_AHEAD_BYTES=160L*1024*1024;
    static final int TRICKLE_BYTES=16*1024;
    static final long TRICKLE_MS=500;
    static final long MAX_DISK_BYTES=6L*1024*1024*1024;
    /** A dropped connection is reopened at the same byte while the player keeps reading what was already downloaded. */
    static final long[] RECONNECT_WAITS_MS={3000,5000,10000,10000,15000,20000,30000,30000,30000,30000,30000};
    /** Optional diagnostics sink (the phone app logs reconnects into its playback report). */
    static volatile Events events;

    interface Events { void event(String text); }

    private static final Object REGISTRY=new Object();
    private static VodStreamBuffer current;
    private static boolean cleaned;

    static VodStreamBuffer acquire(Context context,Uri uri,DataSource.Factory factory) {
        VodStreamBuffer previous,result;
        synchronized(REGISTRY) {
            if(current!=null && current.uri.equals(uri) && !current.released) return current;
            File dir=new File(context.getCacheDir(),"vod-buffer");
            if(!cleaned) { deleteContents(dir); cleaned=true; }
            dir.mkdirs();
            previous=current; current=result=new VodStreamBuffer(dir,uri,factory);
        }
        if(previous!=null) previous.release();
        return result;
    }

    /** The player of this film is closed for good: stop downloading, close the connection and delete the cached file. */
    static void release(Uri uri) {
        VodStreamBuffer previous;
        synchronized(REGISTRY) { if(current==null || !current.uri.equals(uri)) return; previous=current; current=null; }
        if(previous!=null) new Thread(previous::release,"vod-buffer-release").start();
    }

    private static void deleteContents(File dir) {
        File[] files=dir.listFiles(); if(files!=null) for(File file:files) file.delete();
    }

    private static final class Range {
        final long start; final File file; final RandomAccessFile data;
        volatile long end; boolean ended,failed,stopped,kick;
        volatile IOException lastError; long lastAttempt;
        DataSource connection;
        Range(long start,File file) throws IOException { this.start=start; this.end=start; this.file=file; this.data=new RandomAccessFile(file,"rw"); }
    }

    final Uri uri;
    private final File dir;
    private final DataSource.Factory factory;
    private final Object lock=new Object(),connecting=new Object();
    private final List<Range> ranges=new ArrayList<>();
    private final long diskLimit;
    private Range active;
    private IOException failure;
    private boolean released;
    private long total=C.LENGTH_UNSET;
    private volatile long readerPosition;
    private Map<String,List<String>> headers=Collections.emptyMap();
    private Uri resolved;
    private int files;

    private VodStreamBuffer(File dir,Uri uri,DataSource.Factory factory) {
        this.dir=dir; this.uri=uri; this.factory=factory;
        this.diskLimit=Math.max(256L*1024*1024,Math.min(MAX_DISK_BYTES,dir.getUsableSpace()*6/10));
    }

    Uri resolvedUri() { synchronized(lock) { return resolved==null?uri:resolved; } }
    Map<String,List<String>> headers() { synchronized(lock) { return headers; } }

    /** Bytes available from {@code position} (C.LENGTH_UNSET when the size is unknown). Opens a connection only when needed. */
    long open(long position) throws IOException {
        boolean connect;
        synchronized(lock) {
            if(released) throw new IOException("Odtwarzanie zostało zamknięte.");
            readerPosition=position;
            connect=!(total!=C.LENGTH_UNSET && position>=total) && find(position)==null && !waitsForActive(position);
            // The player retries after a reported error: let a waiting reconnect try now instead of at its schedule.
            if(active!=null && active.lastError!=null) { active.kick=true; lock.notifyAll(); }
        }
        if(connect) startAt(position);
        synchronized(lock) { return total==C.LENGTH_UNSET?C.LENGTH_UNSET:Math.max(0,total-position); }
    }

    int read(long position,byte[] target,int offset,int length) throws IOException {
        if(length==0) return 0;
        while(true) {
            Range source; boolean connect=false;
            synchronized(lock) {
                if(released) throw new IOException("Odtwarzanie zostało zamknięte.");
                readerPosition=position;
                if(total!=C.LENGTH_UNSET && position>=total) return C.RESULT_END_OF_INPUT;
                source=find(position);
                if(source==null) {
                    Range downloading=active;
                    if(downloading!=null && downloading.failed && failure!=null && position>=downloading.start && position<=downloading.end+WAIT_AHEAD_BYTES) {
                        // The download could not reconnect: report it (the player shows the reason and retries).
                        IOException error=failure; failure=null; downloading.stopped=true; active=null; throw error;
                    }
                    if(waitsForActive(position)) {
                        // Everything downloaded is used up and the connection is broken: tell the player now (it shows
                        // the reason and retries) instead of a silent wait; the download keeps reconnecting meanwhile.
                        IOException broken=downloading.lastError;
                        if(broken!=null && position>=downloading.end) throw broken;
                        try { lock.wait(1000); } catch(InterruptedException canceled) { Thread.currentThread().interrupt(); throw new InterruptedIOException("Odczyt anulowany."); }
                        continue;
                    }
                    connect=true;
                }
            }
            if(connect) { startAt(position); continue; }
            try {
                // RandomAccessFile, not its FileChannel: a canceled read (seek, restart) interrupts this thread, and an
                // interrupted FileChannel closes itself for every later reader.
                int count;
                synchronized(source.data) { source.data.seek(position-source.start); count=source.data.read(target,offset,(int)Math.min(length,source.end-position)); }
                if(count>0) return count;
            } catch(IOException closed) {
                synchronized(lock) { if(ranges.contains(source)) throw closed; } // otherwise removed to free space: look again
            }
            if(Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Odczyt anulowany.");
        }
    }

    private Range find(long position) {
        for(Range range:ranges) if(position>=range.start && position<range.end) return range;
        return null;
    }

    private boolean waitsForActive(long position) {
        Range downloading=active;
        return downloading!=null && !downloading.failed && !downloading.ended && !downloading.stopped
            && position>=downloading.start && position<=downloading.end+WAIT_AHEAD_BYTES;
    }

    private void startAt(long position) throws IOException {
        synchronized(connecting) {
            synchronized(lock) {
                if(released) throw new IOException("Odtwarzanie zostało zamknięte.");
                if(find(position)!=null || waitsForActive(position)) return; // another reader already connected
            }
            stopActive();
            DataSource connection=factory.createDataSource();
            long length;
            try { length=connection.open(new DataSpec.Builder().setUri(uri).setPosition(position).build()); }
            catch(IOException | RuntimeException error) { closeQuietly(connection); throw error; }
            Range range;
            synchronized(lock) {
                if(released) { closeQuietly(connection); throw new IOException("Odtwarzanie zostało zamknięte."); }
                if(length!=C.LENGTH_UNSET) total=position+length;
                headers=connection.getResponseHeaders(); resolved=connection.getUri();
                try { range=new Range(position,new File(dir,"part-"+(files++))); }
                catch(IOException disk) { closeQuietly(connection); throw disk; }
                range.connection=connection; ranges.add(range); active=range; failure=null;
            }
            Thread worker=new Thread(() -> download(range),"vod-download"); worker.setDaemon(true); worker.start();
        }
    }

    private void stopActive() {
        Range previous;
        synchronized(lock) { previous=active; active=null; if(previous!=null) previous.stopped=true; lock.notifyAll(); }
        if(previous!=null) closeConnection(previous);
    }

    private void closeConnection(Range range) {
        DataSource connection;
        synchronized(range) { connection=range.connection; range.connection=null; }
        closeQuietly(connection);
    }

    private static void closeQuietly(DataSource source) {
        if(source==null) return;
        try { source.close(); } catch(IOException | RuntimeException ignored) { /* the connection is gone either way */ }
    }

    private void download(Range range) {
        byte[] buffer=new byte[64*1024]; int attempt=0; IOException lastError=null;
        try {
            while(true) {
                DataSource connection;
                synchronized(range) { if(range.stopped || released) return; connection=range.connection; }
                if(connection==null) {
                    if(attempt>=RECONNECT_WAITS_MS.length) { fail(range,lastError==null?new IOException("Połączenie z dostawcą zostało przerwane."):lastError); return; }
                    long wait=RECONNECT_WAITS_MS[attempt++];
                    report("vod_buffer_reconnect attempt="+attempt+" wait_ms="+wait+" offset="+range.end);
                    if(!pause(range,wait)) return;
                    range.lastAttempt=android.os.SystemClock.elapsedRealtime();
                    DataSource next=factory.createDataSource();
                    try { next.open(new DataSpec.Builder().setUri(uri).setPosition(range.end).build()); }
                    catch(IOException | RuntimeException error) { lastError=asIo(error); range.lastError=lastError; closeQuietly(next); continue; }
                    synchronized(range) { if(range.stopped || released) { closeQuietly(next); return; } range.connection=next; }
                    range.lastError=null;
                    continue;
                }
                long ahead=range.end-readerPosition;
                boolean trickle=ahead>AHEAD_BYTES;
                if(trickle && !pause(range,TRICKLE_MS)) return;
                if(onDisk()>diskLimit && !trim()) { if(!pause(range,1000)) return; continue; }
                int count;
                try { count=connection.read(buffer,0,trickle?TRICKLE_BYTES:buffer.length); }
                catch(IOException | RuntimeException error) {
                    if(range.stopped || released) return;
                    lastError=asIo(error); report("vod_buffer_dropped offset="+range.end); closeConnection(range);
                    synchronized(lock) { range.lastError=lastError; range.lastAttempt=android.os.SystemClock.elapsedRealtime(); lock.notifyAll(); }
                    continue;
                }
                if(count==C.RESULT_END_OF_INPUT) {
                    synchronized(lock) { range.ended=true; if(total==C.LENGTH_UNSET) total=range.end; lock.notifyAll(); }
                    return;
                }
                if(count<=0) continue;
                synchronized(range.data) { range.data.seek(range.end-range.start); range.data.write(buffer,0,count); }
                attempt=0;
                synchronized(lock) { range.end+=count; lock.notifyAll(); }
            }
        } catch(Throwable error) {
            if(!range.stopped && !released) fail(range,asIo(error));
        } finally { closeConnection(range); }
    }

    private boolean pause(Range range,long ms) {
        synchronized(lock) {
            long until=android.os.SystemClock.elapsedRealtime()+ms;
            while(!range.stopped && !released) {
                long now=android.os.SystemClock.elapsedRealtime(),left=until-now; if(left<=0) return true;
                // A reconnect asked for by the player, at most one attempt every 3 s.
                if(range.kick && range.connection==null) { long gap=range.lastAttempt+3000-now; if(gap<=0) { range.kick=false; return true; } left=Math.min(left,gap); }
                try { lock.wait(left); } catch(InterruptedException interrupted) { return false; }
            }
            return false;
        }
    }

    private void fail(Range range,IOException error) {
        report("vod_buffer_failed offset="+range.end);
        synchronized(lock) { range.failed=true; if(active==range) failure=error; lock.notifyAll(); }
    }

    private long onDisk() {
        synchronized(lock) { long sum=0; for(Range range:ranges) sum+=range.end-range.start; return sum; }
    }

    /** Frees space by removing downloaded parts the player is not reading; false when nothing can be removed. */
    private boolean trim() {
        List<Range> removed=new ArrayList<>();
        synchronized(lock) {
            long sum=0; for(Range range:ranges) sum+=range.end-range.start;
            for(Range range:new ArrayList<>(ranges)) {
                if(sum<=diskLimit) break;
                if(range==active || (readerPosition>=range.start && readerPosition<=range.end)) continue;
                ranges.remove(range); removed.add(range); sum-=range.end-range.start;
            }
        }
        for(Range range:removed) { try { range.data.close(); } catch(IOException ignored) { } range.file.delete(); }
        return !removed.isEmpty();
    }

    private void release() {
        List<Range> all;
        synchronized(lock) { released=true; all=new ArrayList<>(ranges); ranges.clear(); active=null; for(Range range:all) range.stopped=true; lock.notifyAll(); }
        for(Range range:all) { closeConnection(range); try { range.data.close(); } catch(IOException ignored) { } range.file.delete(); }
    }

    private static IOException asIo(Throwable error) { return error instanceof IOException?(IOException)error:new IOException(error); }
    private static void report(String text) { Events sink=events; if(sink!=null) try { sink.event(text); } catch(RuntimeException ignored) { } }
}
