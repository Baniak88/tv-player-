package pl.tvplayer;

import androidx.media3.common.C;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class AndroidLoadErrorPolicy extends DefaultLoadErrorHandlingPolicy {
    private static final long DEFAULT_WAIT_MS = 5000;
    private static final long MAX_WAIT_MS = 30000;

    /**
     * A film or episode that already downloaded data and then lost its connection keeps playing from the buffer
     * (30-90 s). The panel refused the reconnect with HTTP 458 for about a minute in the field, so keep trying quietly
     * in the background during that time instead of giving up after one attempt and stopping when the buffer ends.
     */
    static final int MID_STREAM_458_RETRIES = 8;
    static final long MID_STREAM_458_WAIT_MS = 10000;
    private final boolean onDemand;

    AndroidLoadErrorPolicy() { this(false); }
    AndroidLoadErrorPolicy(boolean onDemand) { this.onDemand = onDemand; }

    @Override public int getMinimumLoadableRetryCount(int dataType) {
        return onDemand ? Math.max(MID_STREAM_458_RETRIES + 1, super.getMinimumLoadableRetryCount(dataType)) : super.getMinimumLoadableRetryCount(dataType);
    }

    @Override public long getRetryDelayMsFor(LoadErrorInfo info) {
        if (AndroidPlaybackErrors.status(info.exception) == 458) {
            if (onDemand && info.loadEventInfo.bytesLoaded > 0 && info.errorCount <= MID_STREAM_458_RETRIES) {
                long asked = sessionRetryDelay(info.exception);
                return Math.max(MID_STREAM_458_WAIT_MS, asked == C.TIME_UNSET ? 0 : asked);
            }
            return info.errorCount == 1 ? sessionRetryDelay(info.exception) : C.TIME_UNSET;
        }
        // A refused password, a missing film and the like will not change by retrying: report them at once (films
        // allow many retries for dropped connections, which would otherwise delay this message by half a minute).
        int status = AndroidPlaybackErrors.status(info.exception);
        if (status >= 400 && status < 500 && status != 408 && status != 429) return C.TIME_UNSET;
        return super.getRetryDelayMsFor(info);
    }

    static long sessionRetryDelay(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpDataSource.InvalidResponseCodeException response && response.responseCode == 458) {
                for (Map.Entry<String, List<String>> header : response.headerFields.entrySet()) {
                    if ("Retry-After".equalsIgnoreCase(header.getKey()) && !header.getValue().isEmpty()) {
                        return retryDelay(header.getValue().get(0), System.currentTimeMillis());
                    }
                }
                return DEFAULT_WAIT_MS;
            }
        }
        return C.TIME_UNSET;
    }

    // Do not retry early when the provider requests a longer wait.
    static long retryDelay(String header, long nowMs) {
        String value = header.trim();
        long delay;
        try {
            if (value.matches("[0-9]+")) {
                long seconds = Long.parseLong(value);
                if (seconds > MAX_WAIT_MS / 1000) return C.TIME_UNSET;
                delay = seconds * 1000;
            } else {
                delay = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME)
                        .toInstant().toEpochMilli() - nowMs;
            }
        } catch (NumberFormatException | DateTimeParseException | ArithmeticException invalid) {
            return C.TIME_UNSET;
        }
        return delay > MAX_WAIT_MS ? C.TIME_UNSET : Math.max(DEFAULT_WAIT_MS, delay);
    }
}
