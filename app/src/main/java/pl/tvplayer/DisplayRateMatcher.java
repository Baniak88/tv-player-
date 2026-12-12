package pl.tvplayer;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.WindowManager;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.Tracks;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.video.VideoFrameMetadataListener;

/**
 * Switches the HDMI refresh rate to match the video (e.g. 50 Hz for Polish 25/50 fps channels) on builds that enable it.
 * Only the window's preferred mode is changed: leaving the player returns the launcher's own mode automatically.
 * Streams rarely declare a frame rate, so it is measured from the first rendered frames.
 */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class DisplayRateMatcher implements VideoFrameMetadataListener {
    private static final int SAMPLES=40;
    private final Activity activity;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final long[] timestamps=new long[SAMPLES];
    private ExoPlayer player;
    private volatile int count;
    private volatile boolean measuring;
    private String videoKey;
    private int requested;

    DisplayRateMatcher(Activity activity) { this.activity=activity; }

    void attach(ExoPlayer next) {
        if(player==next) return;
        detach(); player=next; videoKey=null;
        if(player!=null && DeviceProfile.refreshMatching(activity)) player.setVideoFrameMetadataListener(this);
    }
    void detach() {
        measuring=false;
        if(player!=null) { try { player.clearVideoFrameMetadataListener(this); } catch(RuntimeException ignored) {} }
        player=null;
    }
    /** Called on the main thread for each track change; a new video format restarts measurement. */
    void tracksChanged(Tracks tracks) {
        if(player==null || !DeviceProfile.refreshMatching(activity)) return;
        Format video=null;
        for(Tracks.Group group:tracks.getGroups()) if(group.getType()==C.TRACK_TYPE_VIDEO) for(int i=0;i<group.length;i++) if(group.isTrackSelected(i)) video=group.getTrackFormat(i);
        if(video==null) return;
        String key=video.width+"x"+video.height+"/"+video.sampleMimeType+"/"+video.frameRate+"/"+mediaUri();
        if(key.equals(videoKey)) return;
        videoKey=key;
        float declared=RefreshRate.standard(video.frameRate);
        if(declared>0) { measuring=false; apply(declared); return; }
        count=0; measuring=true;
    }
    private String mediaUri() {
        androidx.media3.common.MediaItem item=player.getCurrentMediaItem();
        return item==null || item.localConfiguration==null?"":String.valueOf(item.localConfiguration.uri);
    }
    @Override public void onVideoFrameAboutToBeRendered(long presentationTimeUs,long releaseTimeNs,Format format,android.media.MediaFormat mediaFormat) {
        if(!measuring) return;
        int index=count; if(index>=SAMPLES) return;
        timestamps[index]=presentationTimeUs; count=index+1;
        if(index+1==SAMPLES) {
            measuring=false;
            float fps=RefreshRate.measured(timestamps,SAMPLES);
            main.post(() -> apply(fps));
        }
    }
    private void apply(float fps) {
        if(player==null || activity.isFinishing() || activity.isInPictureInPictureMode() || !DeviceProfile.refreshMatching(activity)) return;
        Display display=activity.getWindowManager().getDefaultDisplay();
        Display.Mode current=display.getMode(); Display.Mode[] modes=display.getSupportedModes();
        int[] ids=new int[modes.length],widths=new int[modes.length],heights=new int[modes.length]; float[] rates=new float[modes.length];
        for(int i=0;i<modes.length;i++) { ids[i]=modes[i].getModeId(); widths[i]=modes[i].getPhysicalWidth(); heights[i]=modes[i].getPhysicalHeight(); rates[i]=modes[i].getRefreshRate(); }
        int mode=RefreshRate.choose(fps,ids,widths,heights,rates,current.getPhysicalWidth(),current.getPhysicalHeight());
        if(mode==0 || mode==requested) return;
        requested=mode;
        WindowManager.LayoutParams params=activity.getWindow().getAttributes(); params.preferredDisplayModeId=mode; activity.getWindow().setAttributes(params);
    }
    /** Return to the system mode, e.g. when the option is switched off while watching. */
    void reset() {
        main.removeCallbacksAndMessages(null); measuring=false; videoKey=null;
        if(requested==0) return; requested=0;
        WindowManager.LayoutParams params=activity.getWindow().getAttributes(); params.preferredDisplayModeId=0; activity.getWindow().setAttributes(params);
    }
}
