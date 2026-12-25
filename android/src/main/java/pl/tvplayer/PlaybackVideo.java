package pl.tvplayer;

import android.app.Activity;
import android.content.Context;
import androidx.annotation.OptIn;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.common.Format;
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
                synchronized(FAILED) { FAILED.clear(); } // an explicit choice gets every decoder a new chance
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

    /**
     * Decoders that took a channel's video but never output a picture, per stream format ("avc1.7A0028"…), for this
     * app session. Reopening with the same decoder only repeated the frozen frame and provoked HTTP 458 from the panel.
     */
    private static final Map<String,Set<String>> FAILED=new HashMap<>();
    private static String key(Format format) { return format==null?"":format.codecs!=null?format.codecs:String.valueOf(format.sampleMimeType); }

    /** Skips decoders that already failed for this format, unless that would leave none. */
    static MediaCodecSelector selector(Context context) {
        MediaCodecSelector base=prefersSoftware(context)?preferSoftwareAvc(MediaCodecSelector.DEFAULT):MediaCodecSelector.DEFAULT;
        return (mime,secure,tunneling) -> {
            List<MediaCodecInfo> candidates=base.getDecoderInfos(mime,secure,tunneling);
            Set<String> failed=new HashSet<>();
            synchronized(FAILED) { for(Map.Entry<String,Set<String>> entry:FAILED.entrySet()) if(entry.getKey().equals(mime) || entry.getKey().startsWith("avc") && MimeTypes.VIDEO_H264.equals(mime) || entry.getKey().startsWith("hvc") && MimeTypes.VIDEO_H265.equals(mime) || entry.getKey().startsWith("hev") && MimeTypes.VIDEO_H265.equals(mime)) failed.addAll(entry.getValue()); }
            if(failed.isEmpty()) return candidates;
            ArrayList<MediaCodecInfo> remaining=new ArrayList<>();
            for(MediaCodecInfo codec:candidates) if(!failed.contains(codec.name)) remaining.add(codec);
            return remaining.isEmpty()?candidates:remaining;
        };
    }

    /**
     * Records that {@code decoder} showed no picture for {@code format}. True when another decoder is left to try;
     * false when every decoder of the device has failed (the caller then stops reopening and explains why).
     */
    static boolean markFailed(Format format,String decoder) {
        if(format==null || format.sampleMimeType==null || decoder==null || decoder.isEmpty() || decoder.equals("unknown")) return false;
        List<MediaCodecInfo> all;
        try { all=MediaCodecUtil.getDecoderInfos(format.sampleMimeType,false,false); }
        catch(MediaCodecUtil.DecoderQueryException e) { return false; }
        synchronized(FAILED) {
            Set<String> failed=FAILED.computeIfAbsent(key(format),k -> new HashSet<>());
            failed.add(decoder);
            for(MediaCodecInfo codec:all) if(!failed.contains(codec.name)) return true;
            return false;
        }
    }

    /** "H.264 High 4:2:2" etc. for the explanation shown when no decoder can display a channel. */
    static String describe(Format format) {
        if(format==null) return "";
        String codecs=format.codecs==null?"":format.codecs;
        if(codecs.startsWith("avc1.") && codecs.length()>=7) {
            String profile;
            switch(codecs.substring(5,7).toUpperCase(java.util.Locale.ROOT)) {
                case "42": profile="Baseline"; break; case "4D": profile="Main"; break; case "58": profile="Extended"; break;
                case "64": profile="High"; break; case "6E": profile="High 10 (10-bit)"; break;
                case "7A": profile="High 4:2:2"; break; case "F4": profile="High 4:4:4"; break; default: profile="";
            }
            return ("H.264 "+profile).trim()+(format.height>0?", "+format.height+(format.width>0 && format.height>0?"p":""):"");
        }
        if(MimeTypes.VIDEO_H265.equals(format.sampleMimeType)) return "H.265/HEVC";
        if(MimeTypes.VIDEO_MPEG2.equals(format.sampleMimeType)) return "MPEG-2";
        return "";
    }
}
