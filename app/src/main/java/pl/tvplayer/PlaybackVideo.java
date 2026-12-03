package pl.tvplayer;

import android.app.Activity;
import android.content.Context;
import androidx.annotation.OptIn;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@OptIn(markerClass=UnstableApi.class)
final class PlaybackVideo {
    static final String LABEL="Dekoder obrazu H.264";

    static boolean prefersSoftware(Context context) {
        return context.getSharedPreferences("playback-video",Context.MODE_PRIVATE).getBoolean("software-avc",false);
    }

    static void choose(Activity activity,Runnable changed) {
        boolean previous=prefersSoftware(activity);
        new Ui.Dialog(activity).setTitle(LABEL)
            .setSingleChoiceItems(new String[]{"Automatycznie","Programowy · tryb zgodności"},previous?1:0,(dialog,index) -> {
                dialog.dismiss();
                boolean software=index==1;
                if(software==previous) return;
                activity.getSharedPreferences("playback-video",Context.MODE_PRIVATE).edit().putBoolean("software-avc",software).apply();
                changed.run();
            }).setNegativeButton("Zamknij",null).show();
    }

    static MediaCodecSelector preferSoftwareAvc(MediaCodecSelector platform) {
        return (mime,secure,tunneling) -> {
            List<MediaCodecInfo> candidates=platform.getDecoderInfos(mime,secure,tunneling);
            if(!MimeTypes.VIDEO_H264.equals(mime) || secure || tunneling) return candidates;
            ArrayList<MediaCodecInfo> ordered=new ArrayList<>(candidates);
            ordered.sort(Comparator.comparing(codec -> !codec.softwareOnly));
            return ordered;
        };
    }
}
