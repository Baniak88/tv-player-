package pl.tvplayer;

import android.app.Activity;
import android.app.AlertDialog;
import android.net.TrafficStats;
import android.os.*;
import android.widget.TextView;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import java.util.Locale;
import java.util.function.Supplier;

/** Live measurements that tell a slow connection from an overloaded decoder. Shows no address or account details. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class PlaybackStats {
    private PlaybackStats() { }
    static void show(Activity activity,Supplier<ExoPlayer> source,boolean live) {
        TextView text=Ui.text(activity,"Pomiar…",16,Ui.TEXT); int side=Ui.dp(activity,24); text.setPadding(side,Ui.dp(activity,8),side,Ui.dp(activity,8)); text.setLineSpacing(0,1.2f);
        Handler ui=new Handler(Looper.getMainLooper());
        Runnable tick=new Runnable() {
            long at=SystemClock.elapsedRealtime(),bytes=TrafficStats.getUidRxBytes(android.os.Process.myUid()),shown=-1; int lost0=-1;
            @Override public void run() {
                long now=SystemClock.elapsedRealtime(),received=TrafficStats.getUidRxBytes(android.os.Process.myUid()); double seconds=Math.max(.001,(now-at)/1000d);
                ExoPlayer player=source.get(); StringBuilder out=new StringBuilder();
                out.append("Urządzenie: ").append(Build.MODEL).append(" · Android ").append(Build.VERSION.RELEASE).append(" · OKTV ").append(BuildConfig.VERSION_NAME);
                if(player!=null) {
                    Format video=player.getVideoFormat(); DecoderCounters counters=player.getVideoDecoderCounters(); if(counters!=null) counters.ensureUpdated();
                    long rendered=counters==null?0:counters.renderedOutputBufferCount; int lost=counters==null?0:counters.droppedBufferCount; if(lost0<0) lost0=lost;
                    out.append("\nObraz: ").append(video==null?"brak":video.width+"×"+video.height+" · "+(video.sampleMimeType==null?"?":video.sampleMimeType.replace("video/","")));
                    out.append("\nKlatki na sekundę: ").append(shown<0 || seconds<.5?"…":String.format(Locale.ROOT,"%.0f",Math.max(0,rendered-shown)/seconds)).append(" · ekran ").append(Math.round(activity.getWindowManager().getDefaultDisplay().getRefreshRate())).append(" Hz");
                    out.append("\nZgubione klatki: ").append(lost).append(" (teraz +").append(Math.max(0,lost-lost0)).append(")");
                    out.append(String.format(Locale.ROOT,"\nZapas w buforze: %.1f s",player.getTotalBufferedDuration()/1000d));
                    if(live) out.append("\nPrzerwy na ładowanie: ").append(LiveLoadControl.interruptions);
                    out.append("\nPobieranie: ").append(shown<0 || seconds<.5?"…":String.format(Locale.ROOT,"%.1f Mb/s",Math.max(0,received-bytes)*8/seconds/1000000));
                    shown=rendered;
                }
                at=now; bytes=received; text.setText(out); ui.postDelayed(this,1000);
            }
        };
        AlertDialog dialog=new Ui.Dialog(activity).setTitle("Informacje o odtwarzaniu").setView(text).setPositiveButton("Zamknij",null).create();
        dialog.setOnDismissListener(d -> ui.removeCallbacksAndMessages(null)); dialog.show(); if(dialog.getWindow()!=null) dialog.getWindow().setGravity(android.view.Gravity.TOP|android.view.Gravity.START); tick.run();
    }
}
