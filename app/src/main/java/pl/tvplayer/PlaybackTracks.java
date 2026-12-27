package pl.tvplayer;

import android.content.Context;
import androidx.media3.common.*;
import java.util.*;

/**
 * Chosen audio and subtitles, remembered separately for television and for films with series.
 * A choice is a language and its position among tracks of that language, because every file numbers its tracks differently.
 * Subtitles are off until chosen, also when the file marks some as default.
 */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class PlaybackTracks {
    record Row(String key,String label,TrackGroup group,int index,boolean selected) {}
    private static android.content.SharedPreferences store(Context context) { return context.getSharedPreferences("playback-tracks",Context.MODE_PRIVATE); }
    private static String name(boolean onDemand,int type) { return (onDemand?"vod":"tv")+(type==C.TRACK_TYPE_TEXT?"-text":"-audio"); }
    static String chosen(Context context,boolean onDemand,int type) { return store(context).getString(name(onDemand,type),""); }
    static void choose(Context context,boolean onDemand,int type,String key) { store(context).edit().putString(name(onDemand,type),key).apply(); }
    private static String language(String value) { if(value==null || value.isEmpty() || value.equals("und")) return ""; String tag=androidx.media3.common.util.Util.normalizeLanguageCode(value); int dash=tag.indexOf('-'); return dash>0?tag.substring(0,dash):tag; }
    static String key(String language,int position) { return language(language)+"#"+position; }

    /** Position of the remembered track in a list of keys: the same one, otherwise the first of that language. */
    static int find(List<String> keys,String wanted) {
        if(wanted.isEmpty()) return -1; int exact=keys.indexOf(wanted); if(exact>=0) return exact;
        String language=wanted.substring(0,wanted.lastIndexOf('#')+1); if(language.equals("#")) return -1;
        for(int i=0;i<keys.size();i++) if(keys.get(i).startsWith(language)) return i;
        return -1;
    }
    static String languageName(String value) {
        String code=language(value); if(code.isEmpty()) return ""; Locale own=Ui.english?Locale.ENGLISH:new Locale("pl"); String name=new Locale(code).getDisplayLanguage(own);
        return name.isEmpty() || name.equals(code)?code.toUpperCase(Locale.ROOT):name.substring(0,1).toUpperCase(own)+name.substring(1);
    }
    static List<Row> rows(Tracks tracks,int type) {
        List<Row> rows=new ArrayList<>(); Map<String,Integer> positions=new HashMap<>(); List<Format> formats=new ArrayList<>(); List<String> labels=new ArrayList<>(),keys=new ArrayList<>(); List<Object[]> found=new ArrayList<>();
        for(Tracks.Group group:tracks.getGroups()) {
            if(group.getType()!=type) continue;
            for(int i=0;i<group.length;i++) {
                if(!group.isTrackSupported(i)) continue; Format format=group.getTrackFormat(i); String code=language(format.language);
                int position=positions.merge(code,1,Integer::sum)-1; String label=format.label!=null && !format.label.trim().isEmpty()?format.label.trim():languageName(format.language);
                labels.add(label.isEmpty()?"Ścieżka "+(labels.size()+1):label); keys.add(code+"#"+position); formats.add(format); found.add(new Object[]{group.getMediaTrackGroup(),i,group.isTrackSelected(i)});
            }
        }
        for(int i=0;i<labels.size();i++) {
            String label=labels.get(i); if(Collections.frequency(labels,label)>1) {
                // Two tracks with one name: tell them apart by the channels, otherwise by number.
                int same=0,before=0; String channels=type==C.TRACK_TYPE_AUDIO && formats.get(i).channelCount>0?PlaybackAudio.channelLayout(formats.get(i).channelCount):"";
                for(int other=0;other<labels.size();other++) if(labels.get(other).equals(label)) { if(other<i) before++; if(formats.get(other).channelCount==formats.get(i).channelCount) same++; }
                label+=channels.isEmpty()?"":" · "+channels; if(same>1 || channels.isEmpty()) label+=" · "+(before+1);
            }
            Object[] track=found.get(i); rows.add(new Row(keys.get(i),label,(TrackGroup)track[0],(Integer)track[1],(Boolean)track[2]));
        }
        return rows;
    }
    /** Before the first picture: the right language from the start and no subtitles that nobody asked for. */
    static TrackSelectionParameters start(Context context,boolean onDemand,TrackSelectionParameters current) {
        String audio=chosen(context,onDemand,C.TRACK_TYPE_AUDIO),language=audio.isEmpty()?"":audio.substring(0,audio.lastIndexOf('#'));
        TrackSelectionParameters.Builder result=current.buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO).clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true);
        if(language.isEmpty()) result.setPreferredAudioLanguages(); else result.setPreferredAudioLanguage(language);
        return result.build();
    }
    /** When the tracks of a stream become known. */
    static void apply(Context context,boolean onDemand,Player player) {
        TrackSelectionParameters current=player.getTrackSelectionParameters(),next=current;
        for(int type:new int[]{C.TRACK_TYPE_AUDIO,C.TRACK_TYPE_TEXT}) {
            String wanted=chosen(context,onDemand,type); if(wanted.isEmpty()) continue; List<Row> rows=rows(player.getCurrentTracks(),type); List<String> keys=new ArrayList<>(); for(Row row:rows) keys.add(row.key());
            int at=find(keys,wanted); if(at>=0 && !rows.get(at).selected()) next=select(next,type,rows.get(at));
        }
        if(!next.equals(current)) player.setTrackSelectionParameters(next);
    }
    static TrackSelectionParameters select(TrackSelectionParameters current,int type,Row row) {
        TrackSelectionParameters.Builder result=current.buildUpon().clearOverridesOfType(type);
        if(row==null) return result.setTrackTypeDisabled(type,type==C.TRACK_TYPE_TEXT).build();
        return result.setTrackTypeDisabled(type,false).addOverride(new TrackSelectionOverride(row.group(),row.index())).build();
    }
}
