package pl.tvplayer;

import android.net.Uri;
import androidx.media3.common.PlaybackException;
import androidx.media3.datasource.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Remembers the first bytes a provider sent, so "container unsupported" can be told apart: a playlist behind a ".ts" or
 * film address (playable as HLS), an empty or text answer from a busy panel (worth another try) or a truly unknown format.
 */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class StreamStart implements DataSource {
    enum Kind { UNKNOWN,EMPTY,PLAYLIST,TEXT,MEDIA }
    private static final int SIZE=64;
    private static final class Head { final Uri uri; final byte[] bytes=new byte[SIZE]; int count; Head(Uri uri) { this.uri=uri; } }
    private static Head latest;

    private final DataSource upstream;
    private Head head;
    private StreamStart(DataSource upstream) { this.upstream=upstream; }
    static DataSource.Factory factory(DataSource.Factory upstream) { return () -> new StreamStart(upstream.createDataSource()); }

    static synchronized Kind kind(Uri uri) { return latest==null || !latest.uri.equals(uri)?Kind.UNKNOWN:classify(latest.bytes,latest.count); }
    static Kind classify(byte[] bytes,int count) {
        if(count==0) return Kind.EMPTY;
        int start=count>=3 && (bytes[0]&255)==0xEF && (bytes[1]&255)==0xBB && (bytes[2]&255)==0xBF?3:0;
        String text=new String(bytes,start,count-start,StandardCharsets.ISO_8859_1).trim();
        if(text.startsWith("#EXTM3U")) return Kind.PLAYLIST;
        for(int i=start;i<count;i++) { int value=bytes[i]&255; if(value<32 && value!=9 && value!=10 && value!=13 || value==127) return Kind.MEDIA; }
        return Kind.TEXT;
    }
    static boolean unsupported(PlaybackException error) { return error!=null && error.errorCode==PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED; }
    /** What to tell the viewer; never quotes the server's answer, which may contain account details. */
    static String explain(Uri uri) {
        switch(kind(uri)) {
            case EMPTY: return "Serwer dostawcy nie wysłał obrazu (pusta odpowiedź). Zamknij odtwarzanie tego konta na innych urządzeniach i spróbuj za chwilę.";
            case TEXT: return "Serwer dostawcy przysłał komunikat zamiast obrazu. Sprawdź ważność konta i spróbuj za chwilę.";
            default: return "Nie można odtworzyć materiału: nieznany format pliku lub transmisji.";
        }
    }

    @Override public long open(DataSpec spec) throws IOException {
        head=null; long length=upstream.open(spec);
        if(spec.position==0) synchronized(StreamStart.class) { latest=head=new Head(spec.uri); }
        return length;
    }
    @Override public int read(byte[] buffer,int offset,int length) throws IOException {
        int count=upstream.read(buffer,offset,length); Head start=head;
        if(start!=null && count>0) synchronized(StreamStart.class) {
            int copied=Math.min(count,SIZE-start.count); System.arraycopy(buffer,offset,start.bytes,start.count,copied); start.count+=copied; if(start.count==SIZE) head=null;
        }
        return count;
    }
    @Override public void addTransferListener(TransferListener listener) { upstream.addTransferListener(listener); }
    @Override public Uri getUri() { return upstream.getUri(); }
    @Override public Map<String,List<String>> getResponseHeaders() { return upstream.getResponseHeaders(); }
    @Override public void close() throws IOException { head=null; upstream.close(); }
}
