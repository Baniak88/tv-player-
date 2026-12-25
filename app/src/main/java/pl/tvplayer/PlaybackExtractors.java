package pl.tvplayer;

import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory;

/** Container settings shared by the Fire Stick and Android players. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class PlaybackExtractors {
    private PlaybackExtractors() { }
    /**
     * IPTV MPEG-TS often sends H.264 recovery points instead of IDR frames and may omit access unit delimiters.
     * Without these flags the picture can wait for an IDR that rarely comes (frozen image, sound continues).
     */
    static final int TS_FLAGS=DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES|DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS;
    static ExtractorsFactory create() {
        return new DefaultExtractorsFactory().setTsExtractorFlags(TS_FLAGS);
    }
}
