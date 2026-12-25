package pl.tvplayer;

import android.net.Uri;
import android.os.SystemClock;
import androidx.media3.common.C;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Films and episodes: a seek past the downloaded part continues on the open connection instead of opening a new one.
 *
 * Panels that allow one connection per account kept counting a just-closed connection and refused the new one with
 * HTTP 458 for a minute or longer, so every seek beyond the buffer ended in an error. The player closes this source when
 * it seeks; the connection is kept for a moment, and when the next request asks for a later position of the same film
 * the bytes in between are read through instead of reconnecting. Anything else (seeking back, another film, leaving the
 * player) closes the kept connection first, so only one connection is ever open.
 */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class SeekReuseDataSource implements DataSource {
    static final long MAX_SKIP_BYTES=96L*1024*1024;
    static final long SKIP_DEADLINE_MS=40000;
    static final long KEEP_MS=3000;
    private static final Object LOCK=new Object();
    private static final ScheduledExecutorService CLOSER=Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread=new Thread(task,"vod-connection"); thread.setDaemon(true); return thread;
    });
    private static Kept kept;

    private static final class Kept {
        final SeekReuseDataSource owner; final Uri uri; final long offset,left; ScheduledFuture<?> expiry;
        Kept(SeekReuseDataSource owner,Uri uri,long offset,long left) { this.owner=owner; this.uri=uri; this.offset=offset; this.left=left; }
    }

    private final DataSource upstream;
    private boolean open,reusable,ended;
    private Uri uri;
    private long offset,left=C.LENGTH_UNSET,limit=C.LENGTH_UNSET;

    SeekReuseDataSource(DataSource upstream) { this.upstream=upstream; }

    /** Bytes to read through to reach {@code position} on a kept connection, or -1 when it cannot serve it. */
    static long skip(Uri keptUri,long keptOffset,long keptLeft,DataSpec spec) {
        if(keptUri==null || !keptUri.equals(spec.uri) || spec.httpMethod!=DataSpec.HTTP_METHOD_GET || spec.httpBody!=null) return -1;
        long distance=spec.position-keptOffset;
        if(distance<0 || distance>MAX_SKIP_BYTES || (keptLeft!=C.LENGTH_UNSET && distance>=keptLeft)) return -1;
        return distance;
    }

    @Override public long open(DataSpec spec) throws IOException {
        Kept previous;
        synchronized(LOCK) { previous=kept; kept=null; if(previous!=null && previous.expiry!=null) previous.expiry.cancel(false); }
        if(previous!=null) {
            long distance=previous.owner==this?skip(previous.uri,previous.offset,previous.left,spec):-1;
            boolean through;
            try { through=distance>=0 && readThrough(distance); }
            catch(InterruptedIOException canceled) { previous.owner.closeUpstream(); throw canceled; }
            if(through) {
                uri=previous.uri; offset=spec.position; left=previous.left==C.LENGTH_UNSET?C.LENGTH_UNSET:previous.left-distance;
                limit=spec.length; ended=false; reusable=true; open=true;
                return left==C.LENGTH_UNSET?spec.length:spec.length==C.LENGTH_UNSET?left:Math.min(left,spec.length);
            }
            previous.owner.closeUpstream();
        }
        // Marked open before the request: a failed open must still be closed (DefaultDataSource refuses the next open otherwise).
        open=true; reusable=false;
        long size=upstream.open(spec);
        ended=false; uri=spec.uri; offset=spec.position; left=spec.length==C.LENGTH_UNSET?size:C.LENGTH_UNSET; limit=spec.length;
        // Only a request for the rest of the file can be continued to a later position.
        reusable=spec.length==C.LENGTH_UNSET && spec.httpMethod==DataSpec.HTTP_METHOD_GET && spec.httpBody==null;
        return size;
    }

    private boolean readThrough(long distance) throws InterruptedIOException {
        byte[] scratch=new byte[64*1024]; long deadline=SystemClock.elapsedRealtime()+SKIP_DEADLINE_MS;
        try {
            while(distance>0) {
                if(Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Przewijanie anulowane.");
                if(SystemClock.elapsedRealtime()>deadline) return false;
                int count=upstream.read(scratch,0,(int)Math.min(scratch.length,distance));
                if(count==C.RESULT_END_OF_INPUT) return false;
                distance-=count;
            }
            return true;
        } catch(InterruptedIOException canceled) { throw canceled; }
        catch(IOException | RuntimeException failed) {
            if(Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Przewijanie anulowane.");
            return false;
        }
    }

    @Override public int read(byte[] buffer,int offset,int length) throws IOException {
        if(length==0) return 0;
        if(limit==0) return C.RESULT_END_OF_INPUT;
        int count;
        try { count=upstream.read(buffer,offset,limit==C.LENGTH_UNSET?length:(int)Math.min(length,limit)); }
        catch(IOException | RuntimeException failed) { reusable=false; throw failed; }
        if(count==C.RESULT_END_OF_INPUT) { ended=true; return count; }
        this.offset+=count;
        if(left!=C.LENGTH_UNSET) { left-=count; if(left<=0) ended=true; }
        if(limit!=C.LENGTH_UNSET) limit-=count;
        return count;
    }

    @Override public void close() throws IOException {
        if(!open) return;
        open=false;
        if(!reusable || ended || uri==null) { upstream.close(); return; }
        Kept keep=new Kept(this,uri,offset,left), replaced;
        synchronized(LOCK) {
            replaced=kept; kept=keep;
            if(replaced!=null && replaced.expiry!=null) replaced.expiry.cancel(false);
            keep.expiry=CLOSER.schedule(() -> {
                // Closed while holding the lock: a new request of this player waits for it instead of racing it.
                synchronized(LOCK) { if(kept!=keep) return; kept=null; closeUpstream(); }
            },KEEP_MS,TimeUnit.MILLISECONDS);
        }
        if(replaced!=null && replaced.owner!=this) replaced.owner.closeUpstream();
    }

    private void closeUpstream() { try { upstream.close(); } catch(IOException | RuntimeException ignored) { /* the connection is gone either way */ } }

    @Override public void addTransferListener(TransferListener listener) { upstream.addTransferListener(listener); }
    @Override public Uri getUri() { return open?upstream.getUri():null; }
    @Override public Map<String,List<String>> getResponseHeaders() { return open?upstream.getResponseHeaders():Collections.emptyMap(); }
}
