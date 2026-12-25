package pl.tvplayer;

import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public class StreamStartTest {
    private static StreamStart.Kind kind(byte[] bytes) { return StreamStart.classify(bytes,bytes.length); }
    private static StreamStart.Kind kind(String text) { return kind(text.getBytes(StandardCharsets.UTF_8)); }
    @Test public void tellsProviderAnswersApart() {
        assertEquals(StreamStart.Kind.EMPTY,kind(""));
        assertEquals(StreamStart.Kind.PLAYLIST,kind("#EXTM3U\n#EXT-X-VERSION:3"));
        assertEquals(StreamStart.Kind.PLAYLIST,kind("\uFEFF#EXTM3U\r\n"));
        assertEquals(StreamStart.Kind.TEXT,kind("<html><body>Limit połączeń</body>"));
        assertEquals(StreamStart.Kind.TEXT,kind("{\"error\":\"max connections\"}"));
        assertEquals(StreamStart.Kind.MEDIA,kind(new byte[]{0x47,0x40,0,0x10,0}));
        assertEquals(StreamStart.Kind.MEDIA,kind(new byte[]{0,0,0,0x20,'f','t','y','p'}));
    }
}
