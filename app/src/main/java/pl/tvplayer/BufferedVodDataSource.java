package pl.tvplayer;

import android.content.Context;
import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Films and episodes read through {@link VodStreamBuffer}. HLS and DASH (playlists and their segments) keep the direct
 * transport: their segments are separate short requests that already work with one connection.
 */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class BufferedVodDataSource implements DataSource {
    /** One factory per film: once a playlist is seen, the whole film uses the direct transport. */
    static DataSource.Factory factory(Context context,DataSource.Factory upstream) {
        Context application=context.getApplicationContext(); AtomicBoolean adaptive=new AtomicBoolean();
        return () -> new BufferedVodDataSource(application,upstream,adaptive);
    }

    static boolean adaptive(Uri uri) {
        String path=uri.getPath()==null?"":uri.getPath().toLowerCase(Locale.ROOT);
        return path.endsWith(".m3u8") || path.endsWith(".m3u") || path.endsWith(".mpd");
    }

    private final Context context;
    private final DataSource.Factory upstream;
    private final AtomicBoolean adaptive;
    private DataSource direct;
    private VodStreamBuffer buffer;
    private long position,limit;

    private BufferedVodDataSource(Context context,DataSource.Factory upstream,AtomicBoolean adaptive) {
        this.context=context; this.upstream=upstream; this.adaptive=adaptive;
    }

    @Override public long open(DataSpec spec) throws IOException {
        if(adaptive(spec.uri) || StreamStart.kind(spec.uri)==StreamStart.Kind.PLAYLIST) adaptive.set(true);
        if(adaptive.get() || spec.httpMethod!=DataSpec.HTTP_METHOD_GET || spec.httpBody!=null || !"http".equals(scheme(spec.uri)) && !"https".equals(scheme(spec.uri))) {
            direct=new SeekReuseDataSource(upstream.createDataSource());
            return direct.open(spec);
        }
        VodStreamBuffer opened=VodStreamBuffer.acquire(context,spec.uri,upstream);
        long available=opened.open(spec.position);
        buffer=opened; position=spec.position; limit=spec.length;
        if(spec.length==C.LENGTH_UNSET) return available;
        return available==C.LENGTH_UNSET?spec.length:Math.min(available,spec.length);
    }

    private static String scheme(Uri uri) { return uri.getScheme()==null?"":uri.getScheme().toLowerCase(Locale.ROOT); }

    @Override public int read(byte[] target,int offset,int length) throws IOException {
        if(direct!=null) return direct.read(target,offset,length);
        if(buffer==null) throw new IOException("Połączenie nie jest otwarte.");
        if(length==0) return 0;
        if(limit==0) return C.RESULT_END_OF_INPUT;
        int count=buffer.read(position,target,offset,limit==C.LENGTH_UNSET?length:(int)Math.min(length,limit));
        if(count>0) { position+=count; if(limit!=C.LENGTH_UNSET) limit-=count; }
        return count;
    }

    @Override public void close() throws IOException {
        DataSource previous=direct; direct=null; buffer=null; // the buffer keeps its connection for the next read
        if(previous!=null) previous.close();
    }

    @Override public void addTransferListener(TransferListener listener) { /* transfer statistics are not needed for single files */ }
    @Override public Uri getUri() { return direct!=null?direct.getUri():buffer!=null?buffer.resolvedUri():null; }
    @Override public Map<String,List<String>> getResponseHeaders() { return direct!=null?direct.getResponseHeaders():buffer!=null?buffer.headers():Collections.emptyMap(); }
}
