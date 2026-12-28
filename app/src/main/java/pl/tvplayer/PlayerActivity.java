package pl.tvplayer;

import android.app.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.util.*;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public class PlayerActivity extends Activity {
    private ExoPlayer player;
    private Player.Listener playbackListener;
    private PlaybackRecovery recovery;
    /**
     * HTTP 458 on films and episodes: the panel still counts the previous connection of this account, sometimes for
     * a minute or more after a dropped connection. Instead of a generic error after two quick retries, wait patiently
     * with a countdown and reopen at the same position by itself (about two minutes in all).
     */
    private static final long[] VOD_SESSION_WAITS_MS={5000,10000,15000,20000,30000,30000,30000,30000,30000};
    private int vodSessionAttempts;
    private long vodSessionDue;
    private final Runnable allowVodRenewal=() -> vodSessionAttempts=0;
    private final Runnable renewVod=new Runnable() {
        @Override public void run() {
            if(player==null || isFinishing() || !player.getPlayWhenReady() || httpStatus(player.getPlayerError())!=458) return;
            long left=vodSessionDue-android.os.SystemClock.elapsedRealtime();
            if(left>0) {
                retry.setText("Spróbuj teraz");
                message.setText("Wznawiam od miejsca przerwania…\nSerwer dostawcy zwalnia jeszcze poprzednie połączenie (HTTP 458), "
                    +"zwykle trwa to 1–2 minuty. Nie trzeba nic robić.\nKolejna próba za "+((left+999)/1000)+" s.");
                infoHandler.postDelayed(this,Math.min(1000,left));
                return;
            }
            reopenVod();
        }
    };
    static int httpStatus(Throwable error) {
        for(Throwable cause=error;cause!=null;cause=cause.getCause())
            if(cause instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException response) return response.responseCode;
        return 0;
    }
    private void reopenVod() {
        if(player==null) return;
        error.setVisibility(View.GONE);
        player.seekTo(player.getCurrentPosition()); player.prepare(); player.play();
    }
    /**
     * A paused film holds its connection open without reading; panels dropped such idle connections and then refused
     * the reconnect with HTTP 458. After a short pause the connection is closed cleanly (the last picture stays);
     * Play opens a new one at the same position.
     */
    private static final long VOD_PAUSE_RELEASE_MS=20000;
    private boolean vodReleased;
    private final Runnable releasePausedVod=() -> {
        if(player==null || !this.onDemand || player.getPlayWhenReady() || player.getPlayerError()!=null
            || player.getPlaybackState()==Player.STATE_IDLE || player.getPlaybackState()==Player.STATE_ENDED) return;
        saveWatchProgress(); vodReleased=true; player.stop();
    };
    private Button retry;
    private PlayerView view;
    private LinearLayout error;
    private TextView message,title;
    private LiveChannelQueue channelQueue;
    private EpisodeQueue episodes;
    private boolean episode;
    private PlaybackAdjustments adjustments;
    private Button full;
    private String url, bookmark;
    private long position;
    private boolean fullscreen=true, onDemand, resumed, enteringPip, television;
    private OrientationEventListener rotation;
    private int sensorOrientation=ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR;
    private LinearLayout toolbar;
    private TvLiveInfoBar liveInfo;
    private TvSidePanels panels;
    private final android.os.Handler infoHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable hideInfo=() -> setLiveInfoVisible(false);
    private final java.util.concurrent.ExecutorService guideWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final int RECORD_FILE=72;
    private int recordingMinutes=60;
    private boolean streamObserved;
    private Channel liveChannel() {
        return new Channel(getIntent().getStringExtra("name"),url,getIntent().getStringExtra("group"),getIntent().getStringExtra("epgId"),onDemand?"movie":"tv",
            getIntent().getStringExtra("guide"),getIntent().getIntExtra("days",0),getIntent().getStringExtra("timezone"));
    }
    private int dp(int value) { return (int)(value*getResources().getDisplayMetrics().density); }
    private Button action(String text) {
        Button b=new Button(this); b.setText(text); b.setTextColor(-1); b.setTextSize(14); b.setAllCaps(false); b.setStateListAnimator(null);
        b.setTypeface(null,android.graphics.Typeface.BOLD); b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(dp(44)); b.setMinimumHeight(dp(44)); b.setPadding(dp(12),0,dp(12),0);
        b.setBackground(Ui.touch(this,0x52000000,22,0x40FFFFFF));
        return b;
    }
    @Override protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(base); android.content.res.Configuration scale=DisplaySettings.override(base); if(scale!=null) applyOverrideConfiguration(scale); }
    @Override public void onCreate(Bundle state) {
        DisplaySettings.apply(this);
        super.onCreate(state);
        if(state!=null && state.getBundle("live_channel")!=null) getIntent().replaceExtras(state.getBundle("live_channel"));
        url=getIntent().getStringExtra("url"); if(url==null) { finish(); return; }
        television=getIntent().getBooleanExtra("television",false) || (getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)==Configuration.UI_MODE_TYPE_TELEVISION;
        if(television) sensorOrientation=ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        String kind=getIntent().getStringExtra("kind");
        onDemand=kind!=null?!kind.equals("tv"):!Channel.infer(url,"","").equals("tv"); episode="episode".equals(kind);
        resumePosition();
        if(state!=null) { position=state.getLong("position"); fullscreen=state.getBoolean("fullscreen",true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_SECURE);
        FrameLayout root=new FrameLayout(this); root.setBackgroundColor(0xFF000000);
        view=new PlayerView(this); view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        if(onDemand) view.setKeepContentOnPlayerReset(true); // the last picture stays while a long pause has released the connection
        View progressBar=view.findViewById(androidx.media3.ui.R.id.exo_progress);
        if(progressBar instanceof androidx.media3.ui.DefaultTimeBar) {
            androidx.media3.ui.DefaultTimeBar timeBar=(androidx.media3.ui.DefaultTimeBar)progressBar;
            timeBar.setPlayedColor(Ui.ACCENT); timeBar.setScrubberColor(Ui.ACCENT); timeBar.setBufferedColor(0x80FFFFFF); timeBar.setUnplayedColor(0x40FFFFFF); timeBar.setAdMarkerColor(Ui.HIGHLIGHT);
        }
        captionStyle(); root.addView(view,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout top=new LinearLayout(this); toolbar=top; top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(dp(12),dp(24),dp(12),dp(18));
        // Soft fade instead of a hard black band, so the picture stays visible behind the controls.
        top.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xD9000000,0x80000000,0x00000000}));
        Button back=action("‹"); Ui.glyph(back,NavIcon.BACK,18,Ui.TEXT); back.setContentDescription("Wróć do biblioteki"); top.addView(back,new LinearLayout.LayoutParams(dp(46),dp(44))); back.setOnClickListener(v -> finish());
        title=new TextView(this); title.setText(getIntent().getStringExtra("name")); title.setTextColor(-1); title.setTextSize(15); title.setMaxLines(2); title.setPadding(dp(10),0,dp(6),0); top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button settings=action("Audio / CC"); top.addView(settings,new LinearLayout.LayoutParams(dp(92),dp(44)));
        settings.setText("Opcje"); settings.setOnClickListener(v -> showOptions());
        full=action("↙"); Ui.glyph(full,NavIcon.SHRINK,18,Ui.TEXT); full.setContentDescription("Włącz lub wyłącz pełny ekran"); top.addView(full,new LinearLayout.LayoutParams(dp(46),dp(44)));
        full.setOnClickListener(v -> { fullscreen=!fullscreen; updateFullscreen(); });
        root.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        if(television) {
            full.setVisibility(View.GONE);
            // TVs crop ~5% of each edge (overscan): keep the title bar and the playback controls inside the safe area.
            DisplaySettings.pad(top,dp(48),dp(28),dp(48),dp(18));
            View controller=view.findViewById(androidx.media3.ui.R.id.exo_controller);
            if(controller!=null) DisplaySettings.pad(controller,dp(48),dp(24),dp(48),dp(28));
            if(progressBar instanceof androidx.media3.ui.DefaultTimeBar) { androidx.media3.ui.DefaultTimeBar timeBar=(androidx.media3.ui.DefaultTimeBar)progressBar; timeBar.setPlayedColor(Ui.TV_GOLD); timeBar.setScrubberColor(Ui.TV_GOLD); }
        }
        if(television && !onDemand) {
            view.setUseController(false); back.setFocusable(false); settings.setFocusable(false);
            liveInfo=new TvLiveInfoBar(this); liveInfo.channel(getIntent().getStringExtra("name")); liveInfo.logo(getIntent().getStringExtra("logo")); DisplaySettings.pad(liveInfo,dp(48),dp(56),dp(48),dp(28));
            liveInfo.guide(null); liveInfo.audio("Audio: oczekiwanie na ścieżkę");
            root.addView(liveInfo,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
            android.graphics.Rect safe=new android.graphics.Rect(); View probe=new View(this); DisplaySettings.pad(probe,0,0,0,0); safe.left=probe.getPaddingLeft();
            panels=new TvSidePanels(this,guideWorker,safe.left,new TvSidePanels.Actions() {
                @Override public void tune(Channel channel,List<Channel> bouquet,String group,boolean favorites) {
                    channelQueue=LiveChannelQueue.of(bouquet,channel.url()); getIntent().putExtra("navigation_scope",true).putExtra("navigation_group",group).putExtra("navigation_query","").putExtra("navigation_favorites",favorites);
                    if(channel.url().equals(url)) showLiveInfo(); else tuneTo(channel);
                }
                @Override public void replay(Channel archive) { startActivity(new android.content.Intent(PlayerActivity.this,PlayerActivity.class).putExtra("television",television).putExtra("url",archive.url()).putExtra("name",archive.name()).putExtra("kind",archive.kind())); }
                @Override public void closed() { view.requestFocus(); }
            });
            root.addView(panels,new FrameLayout.LayoutParams(-1,-1));
        }
        // The top bar follows the player controls everywhere: films and series hide it together with the controls, like live TV.
        view.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener)(visibility -> { captionsAbove(visibility==View.VISIBLE && !isInPictureInPictureMode()?.2f:0); if(liveInfo==null && !isInPictureInPictureMode()) toolbar.setVisibility(visibility); }));
        if(onDemand && !television) view.setControllerShowTimeoutMs(4000);
        if(!television && !onDemand) {
            view.setShowPreviousButton(true); view.setShowNextButton(true); view.setShowRewindButton(false); view.setShowFastForwardButton(false);
            view.setControllerShowTimeoutMs(4000);
            view.setControllerAutoShow(false);
            // Same as films and series: a tap shows the bars, the next tap (or 4 s) hides them.
            view.setControllerHideOnTouch(true);
        }
        error=new LinearLayout(this); error.setOrientation(LinearLayout.VERTICAL); error.setGravity(Gravity.CENTER);
        error.setBackground(Ui.shape(this,Ui.NAVY?0xFF102034:0xFF1A262B,22,0x33FFFFFF)); error.setPadding(dp(24),dp(20),dp(24),dp(20));
        message=new TextView(this); message.setTextColor(-1); message.setTextSize(17); message.setGravity(Gravity.CENTER); error.addView(message);
        retry=action("Spróbuj ponownie"); Ui.televisionButton(retry,true); retry.setPadding(dp(24),0,dp(24),0); LinearLayout.LayoutParams again=new LinearLayout.LayoutParams(-2,dp(48)); again.topMargin=dp(18); error.addView(retry,again);
        retry.setOnClickListener(v -> {
            if(player==null) return;
            error.setVisibility(View.GONE);
            // A manual retry after HTTP 458 reopens at once and gets the whole patient schedule again.
            if(onDemand && httpStatus(player.getPlayerError())==458) { infoHandler.removeCallbacks(renewVod); vodSessionAttempts=0; reopenVod(); }
            else if(recovery!=null) recovery.retryNow(); else { player.prepare(); player.play(); }
        });
        error.setVisibility(View.GONE); root.addView(error,new FrameLayout.LayoutParams(Math.min(dp(520),Math.min(getResources().getDisplayMetrics().widthPixels,getResources().getDisplayMetrics().heightPixels)-dp(32)),-2,Gravity.CENTER));
        rotation=new OrientationEventListener(this,android.hardware.SensorManager.SENSOR_DELAY_NORMAL) {
            @Override public void onOrientationChanged(int angle) {
                if(television || !resumed || !fullscreen || enteringPip || isInPictureInPictureMode()) return;
                int requested=FullscreenRotation.requested(angle,sensorOrientation);
                if(requested!=sensorOrientation) { sensorOrientation=requested; setRequestedOrientation(requested); revealLiveControls(); }
            }
        };
        if(!television) adjustments=new PlaybackAdjustments(this,root,state);
        setContentView(root); updateFullscreen(); Ui.localize(root);
        if(!onDemand) loadChannelQueue(); else if(episode) loadEpisodes();
        // The system may drop the fullscreen flags (focus change, dialogs, rotation); restore them.
        getWindow().getDecorView().setOnSystemUiVisibilityChangeListener(visibility -> {
            if(fullscreen && (visibility & View.SYSTEM_UI_FLAG_FULLSCREEN)==0) root.postDelayed(this::restoreImmersive,1500);
        });
    }
    /** Where to start this film or episode: its own remembered place. */
    private void resumePosition() {
        try {
            byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(url.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            bookmark=android.util.Base64.encodeToString(hash,android.util.Base64.NO_WRAP);
        } catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        position=onDemand?getPreferences(MODE_PRIVATE).getLong(bookmark,0):0;
        if(onDemand) { WatchProgress.Entry saved=WatchProgress.read(this,url); if(saved.updated()>0) position=saved.completed()?0:saved.position(); }
    }
    private void loadChannelQueue() {
        channelQueue=LiveChannelQueue.restore(getIntent().getStringExtra("navigation_session"),url); if(channelQueue!=null) return;
        final String selected=url; final boolean explicit=getIntent().getBooleanExtra("navigation_scope",false);
        guideWorker.execute(() -> {
            try {
                Set<String> favorites=new HashSet<>(); List<Channel> channels=new LibraryStore(this).loadSection("tv",favorites); String group=getIntent().getStringExtra("navigation_group");
                if(!explicit) { group=""; for(Channel channel:channels) if(channel.url().equals(selected)) { group=channel.group(); break; } }
                LiveChannelQueue restored=LiveChannelQueue.rebuild(channels,favorites,group,getIntent().getStringExtra("navigation_query"),getIntent().getBooleanExtra("navigation_favorites",false),selected);
                runOnUiThread(() -> { if(isDestroyed() || !selected.equals(url)) return; channelQueue=restored; if(player!=null && restored.canNavigate()) { view.setPlayer(channelControls(player)); describeChannelButtons(); revealLiveControls(); } });
            } catch(Exception ignored) { /* Direct streams stay playable without a saved navigation list. */ }
        });
    }
    private Player channelControls(ExoPlayer delegate) {
        return new ForwardingPlayer(delegate) {
            private boolean previousCommand(int command) { return command==Player.COMMAND_SEEK_TO_PREVIOUS || command==Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM; }
            private boolean navigable(int command) { return onDemand?episodes!=null && episodes.has(previousCommand(command)?-1:1):channelQueue!=null && channelQueue.canNavigate(); }
            private boolean navigationCommand(int command) { return command==Player.COMMAND_SEEK_TO_PREVIOUS || command==Player.COMMAND_SEEK_TO_NEXT || command==Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM || command==Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM; }
            @Override public boolean isCommandAvailable(int command) { return navigationCommand(command)?navigable(command):super.isCommandAvailable(command); }
            @Override public Player.Commands getAvailableCommands() {
                Player.Commands.Builder commands=super.getAvailableCommands().buildUpon();
                for(int command:new int[]{Player.COMMAND_SEEK_TO_PREVIOUS,Player.COMMAND_SEEK_TO_NEXT,Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM}) { if(navigable(command)) commands.add(command); else commands.remove(command); } return commands.build();
            }
            @Override public void seekToPrevious() { navigate(-1); }
            @Override public void seekToPreviousMediaItem() { navigate(-1); }
            @Override public void seekToNext() { navigate(1); }
            @Override public void seekToNextMediaItem() { navigate(1); }
        };
    }
    private void describeChannelButtons() {
        View previous=view.findViewById(androidx.media3.ui.R.id.exo_prev),next=view.findViewById(androidx.media3.ui.R.id.exo_next);
        if(previous!=null) previous.setContentDescription(Ui.tr(onDemand?"Poprzedni odcinek":"Poprzedni kanał")); if(next!=null) next.setContentDescription(Ui.tr(onDemand?"Następny odcinek":"Następny kanał"));
    }
    private void navigate(int offset) { if(onDemand) changeEpisode(offset); else changeChannel(offset); }
    /** Arrows are live as soon as the order of episodes is known; films keep their usual buttons. */
    private boolean arrows() { return onDemand?episodes!=null:!television; }
    private void loadEpisodes() {
        episodes=EpisodeQueue.restore(getIntent().getStringExtra("episodes_session"),url); if(episodes!=null) return;
        final String selected=url,series=getIntent().getStringExtra("episodes_series");
        guideWorker.execute(() -> {
            try {
                EpisodeQueue restored=EpisodeQueue.rebuild(this,series,selected); if(restored==null) return;
                runOnUiThread(() -> { if(isDestroyed() || !selected.equals(url)) return; episodes=restored; if(player!=null) { view.setPlayer(channelControls(player)); describeChannelButtons(); } });
            } catch(Exception ignored) { /* The episode plays without its neighbours. */ }
        });
    }
    private void changeEpisode(int offset) {
        if(episodes==null || !resumed || isFinishing() || isDestroyed() || enteringPip || isInPictureInPictureMode()) return; Channel next=episodes.move(offset); if(next==null) return;
        View focused=getCurrentFocus(); int button=focused==null?0:focused.getId(); saveWatchProgress();
        if(player!=null) { closeRecovery(); view.setKeepContentOnPlayerReset(false); view.setPlayer(null); view.setKeepContentOnPlayerReset(true); player.release(); player=null; } stopStreamObservation();
        VodStreamBuffer.release(android.net.Uri.parse(url)); // one connection at a time: the previous episode ends before the next one opens
        url=next.url(); getIntent().putExtra("url",url).putExtra("name",next.name()).putExtra("logo",next.logo());
        resumePosition(); title.setText(next.name()); error.setVisibility(View.GONE); startPlayback(); view.showController();
        // The buttons were switched off for a moment; the remote stays where it was, or on Play at either end of the series.
        View same=button==0?null:view.findViewById(button); if(television && (same==null || !same.isEnabled() || !same.requestFocus())) { View playing=view.findViewById(androidx.media3.ui.R.id.exo_play_pause); if(playing!=null) playing.requestFocus(); }
    }
    private void chooseEpisode() {
        if(episodes==null) return;
        new Ui.Dialog(this).setTitle("Lista odcinków").setSingleChoiceItems(episodes.names(),episodes.index(),(dialog,index) -> { dialog.dismiss(); if(index!=episodes.index()) changeEpisode(index-episodes.index()); }).setNegativeButton("Zamknij",null).show();
    }
    /** Subtitles at the bottom, white with a dark edge, unless the system has its own caption style; above the controls while they are shown. */
    private void captionStyle() {
        androidx.media3.ui.SubtitleView captions=view.getSubtitleView(); if(captions==null) return;
        android.view.accessibility.CaptioningManager system=(android.view.accessibility.CaptioningManager)getSystemService(CAPTIONING_SERVICE);
        if(system==null || !system.isEnabled()) captions.setStyle(new androidx.media3.ui.CaptionStyleCompat(0xFFFFFFFF,0,0,androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,0xFF000000,null));
    }
    private void captionsAbove(float height) { androidx.media3.ui.SubtitleView captions=view.getSubtitleView(); if(captions!=null) captions.setBottomPaddingFraction(Math.max(height,androidx.media3.ui.SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION)); }
    private void changeChannel(int offset) {
        if(onDemand || channelQueue==null || !resumed || isFinishing() || isDestroyed() || enteringPip || isInPictureInPictureMode()) return; Channel channel=channelQueue.move(offset); if(channel!=null) tuneTo(channel);
    }
    private void tuneTo(Channel channel) {
        // One player: stop the old source before opening the next and retain the decoder/audio output.
        ExoPlayer reusable=player;
        if(player!=null) { closeRecovery(); view.setPlayer(null); if(playbackListener!=null) player.removeListener(playbackListener); player.stop(); player=null; } stopStreamObservation();
        url=channel.url(); position=0;
        getIntent().putExtra("url",url).putExtra("name",channel.name()).putExtra("kind","tv").putExtra("group",channel.group()).putExtra("logo",channel.logo()).putExtra("guide",channel.guideUrl()).putExtra("epgId",channel.epgId()).putExtra("days",channel.archiveDays()).putExtra("timezone",channel.timezone());
        title.setText(channel.name()); error.setVisibility(View.GONE); startPlayback(reusable); revealLiveControls();
        if(liveInfo!=null) { liveInfo.channel(channel.name()); liveInfo.logo(channel.logo()); liveInfo.guide(null); showLiveInfo(); }
    }
    private void restoreImmersive() {
        if(isFinishing() || !fullscreen || enteringPip || isInPictureInPictureMode()) return;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) { super.onWindowFocusChanged(hasFocus); if(hasFocus) { restoreImmersive(); if(liveInfo==null) revealLiveControls(); } }
    private void updateFullscreen() {
        if(television) { fullscreen=true; sensorOrientation=ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE; }
        if(enteringPip || isInPictureInPictureMode()) return;
        setRequestedOrientation(fullscreen?sensorOrientation:ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        if(rotation!=null) { if(!television && fullscreen && resumed && !enteringPip && !isInPictureInPictureMode()) rotation.enable(); else rotation.disable(); }
        int flags=fullscreen?View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION:0;
        getWindow().getDecorView().setSystemUiVisibility(flags);
        FrameLayout.LayoutParams size=(FrameLayout.LayoutParams)view.getLayoutParams();
        size.height=fullscreen?-1:dp(240); size.gravity=Gravity.CENTER; view.setLayoutParams(size);
        full.setText(fullscreen?"↙":"⤢"); Ui.glyph(full,fullscreen?NavIcon.SHRINK:NavIcon.FULL,18,Ui.TEXT);
    }
    private void revealLiveControls() {
        if(liveInfo!=null) { showLiveInfo(); return; }
        if(view==null || television || onDemand || !resumed || isFinishing() || enteringPip || isInPictureInPictureMode()) return;
        view.showController();
    }
    private void setLiveInfoVisible(boolean visible) {
        if(liveInfo==null) return;
        // The receiver-style infobar carries the channel name and key hints; the touch toolbar (whose buttons a remote cannot reach) stays hidden.
        liveInfo.setVisibility(visible?View.VISIBLE:View.GONE); toolbar.setVisibility(View.GONE); captionsAbove(visible?.32f:0);
        infoHandler.removeCallbacks(hideInfo);
    }
    private void showLiveInfo() {
        if(liveInfo==null || !resumed || isFinishing() || enteringPip || isInPictureInPictureMode() || panels!=null && panels.open()) return;
        setLiveInfoVisible(true); liveInfo.update();
        if(player!=null) liveInfo.audio(PlaybackAudio.description(player.getCurrentTracks()));
        String requestedUrl=url;
        GuideRepository.get(this).request(liveChannel(),false,data -> { if(resumed && !isDestroyed() && liveInfo!=null && requestedUrl.equals(url)) liveInfo.guide(data); });
        infoHandler.postDelayed(hideInfo,6500);
    }
    @Override public void onBackPressed() { if(panels!=null && panels.open()) { panels.close(); return; } if(liveInfo!=null && liveInfo.getVisibility()==View.VISIBLE) { setLiveInfoVisible(false); return; } super.onBackPressed(); }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if(adjustments!=null) {
            int result=adjustments.touch(event,view,toolbar,resumed && fullscreen && !enteringPip && !isInPictureInPictureMode() && !error.isShown());
            if(result==PlaybackAdjustments.START) { MotionEvent cancel=MotionEvent.obtain(event); cancel.setAction(MotionEvent.ACTION_CANCEL); super.dispatchTouchEvent(cancel); cancel.recycle(); }
            if(result!=PlaybackAdjustments.PASS) return true;
        }
        // Let the tapped view finish its click before controls can change focus or visibility.
        boolean handled=super.dispatchTouchEvent(event);
        // Live TV taps are handled by the player view itself (toggle), exactly like films and series.
        return handled;
    }
    @Override public void onConfigurationChanged(Configuration config) { super.onConfigurationChanged(config); if(!isInPictureInPictureMode()) { updateFullscreen(); revealLiveControls(); } }
    private void showOptions() {
        List<String> labels=new ArrayList<>(Arrays.asList("Ścieżka audio","Napisy","Odtwórz od początku","Obraz w obrazie (PiP)"));
        // First and easiest to reach: reopen the channel when the picture or sound misbehaves, without leaving it.
        if(episodes!=null) { if(episodes.has(-1)) labels.add(0,"Poprzedni odcinek"); if(episodes.has(1)) labels.add(0,"Następny odcinek"); labels.add(labels.indexOf("Ścieżka audio"),"Lista odcinków"); }
        final int shift=onDemand?labels.indexOf("Ścieżka audio"):2; if(!onDemand) { labels.add(0,"Odśwież obraz"); labels.add(1,"Informacje o odtwarzaniu"); }
        if(!onDemand) { labels.add("Program TV i archiwum"); labels.add(RecordingService.active?"Zatrzymaj nagrywanie":"Nagraj kanał do pliku"); }
        labels.add("Cofnij o 30 sekund");
        if(adjustments!=null) labels.add("Głośność i jasność");
        labels.add("Połączenie internetowe");
        if(television) labels.add("Zgodność dźwięku");
        if(onDemand) labels.add("Informacje o odtwarzaniu");
        android.content.DialogInterface.OnClickListener choose=(d,index) -> {
            if(labels.get(index).equals("Odśwież obraz")) { reloadPlayback(); return; }
            if(labels.get(index).equals("Następny odcinek")) { changeEpisode(1); return; }
            if(labels.get(index).equals("Poprzedni odcinek")) { changeEpisode(-1); return; }
            if(labels.get(index).equals("Lista odcinków")) { chooseEpisode(); return; }
            final int i=index-shift;
            if(labels.get(index).equals("Informacje o odtwarzaniu")) { PlaybackStats.show(this,() -> player,!onDemand); return; }
            if(labels.get(index).equals("Zgodność dźwięku")) { chooseAudioOutput(); return; }
            if(labels.get(index).equals("Połączenie internetowe")) { PlaybackSettings.choose(this,() -> {
                boolean playing=player!=null && player.getPlayWhenReady();
                TrackSelectionParameters selections=player==null?null:player.getTrackSelectionParameters();
                if(player!=null && onDemand) position=player.getCurrentPosition();
                if(player!=null) { closeRecovery(); view.setPlayer(null); player.release(); player=null; } stopStreamObservation(); error.setVisibility(View.GONE); startPlayback(); if(player!=null && !playing) player.pause();
                if(player!=null && selections!=null) player.setTrackSelectionParameters(PlaybackSettings.tracks(this,selections));
            }); return; }
            if(labels.get(index).equals("Głośność i jasność")) { adjustments.showDialog(); return; }
            if(labels.get(index).equals("Cofnij o 30 sekund")) {
                if(player!=null && player.isCurrentMediaItemSeekable()) player.seekTo(Math.max(0,player.getCurrentPosition()-30000));
                else Toast.makeText(this,"Źródło nie udostępnia przewijania. Dla TV sprawdź archiwum w EPG.",Toast.LENGTH_LONG).show();
                return;
            }
            switch(i) {
                case 0: chooseTrack(C.TRACK_TYPE_AUDIO); break;
                case 1: chooseTrack(C.TRACK_TYPE_TEXT); break;
                case 2:
                    if(!onDemand) openGuide(); else if(player!=null) player.seekTo(0);
                    break;
                case 3: enterPip(); break;
                case 4: openGuide(); break;
                case 5: if(RecordingService.active) stopService(new android.content.Intent(this,RecordingService.class)); else chooseRecording(); break;
            }
        };
        if(television) { televisionOptions(labels,choose); return; }
        new Ui.Dialog(this).setTitle("Opcje odtwarzania").setAdapter(optionRows(labels),choose).show();
    }
    /** TV options: a dark panel of our own (not the light Fire OS dialog) docked inside the overscan-safe area on the right. */
    private void televisionOptions(List<String> labels,android.content.DialogInterface.OnClickListener choose) {
        android.app.Dialog panel=new android.app.Dialog(this,android.R.style.Theme_Translucent_NoTitleBar);
        FrameLayout root=new FrameLayout(this); root.setBackgroundColor(0x66000000); root.setOnClickListener(v -> panel.dismiss());
        LinearLayout card=new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setClickable(true); card.setPadding(0,dp(14),0,dp(10));
        card.setBackground(Ui.shape(this,0xF2162126,22,0x33FFFFFF)); card.setClipToOutline(true);
        TextView heading=new TextView(this); heading.setText("Opcje odtwarzania"); heading.setTextSize(18); heading.setTextColor(Ui.TEXT); heading.setTypeface(null,android.graphics.Typeface.BOLD); heading.setPadding(dp(20),0,dp(20),dp(10)); card.addView(heading);
        ListView list=new ListView(this); list.setAdapter(optionRows(labels)); list.setDivider(new android.graphics.drawable.ColorDrawable(0x14FFFFFF)); list.setDividerHeight(Math.max(1,dp(1)));
        list.setSelector(new android.graphics.drawable.InsetDrawable(Look.cursor(this,14,0x33FFFFFF),dp(8),0,dp(8),0)); list.setDrawSelectorOnTop(false); list.setOnItemClickListener((parent,view,index,id) -> { panel.dismiss(); choose.onClick(panel,index); });
        card.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(card,new FrameLayout.LayoutParams(dp(420),-1,Gravity.END)); DisplaySettings.pad(root,dp(48),dp(32),dp(48),dp(32));
        panel.setContentView(root); Ui.localize(root);
        if(panel.getWindow()!=null) { panel.getWindow().setLayout(-1,-1); panel.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN); }
        panel.show(); list.requestFocus();
    }
    private void chooseAudioOutput() {
        boolean previous=PlaybackAudio.pcm(this);
        new Ui.Dialog(this).setTitle("Zgodność dźwięku")
            .setSingleChoiceItems(new String[]{"Automatycznie · HDMI / Dolby","Stereo PCM · gdy brak dźwięku"},previous?1:0,(dialog,index) -> {
                dialog.dismiss(); if(previous==(index==1)) return;
                PlaybackAudio.pcm(this,index==1);
                if(player==null) return;
                boolean playing=player.getPlayWhenReady(); position=onDemand?player.getCurrentPosition():0;
                TrackSelectionParameters tracks=player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO).setTrackTypeDisabled(C.TRACK_TYPE_AUDIO,false)
                    .setMaxAudioChannelCount(Integer.MAX_VALUE).setPreferredAudioMimeTypes().build();
                closeRecovery(); view.setPlayer(null); player.release(); player=null; stopStreamObservation(); error.setVisibility(View.GONE);
                startPlayback(); player.setTrackSelectionParameters(PlaybackAudio.tracks(this,PlaybackSettings.tracks(this,tracks))); if(!playing) player.pause();
            }).setNegativeButton("Zamknij",null).show();
    }
    /** Options as large rows with an icon and a one-line hint; labels stay exact for accessibility services. */
    private ListAdapter optionRows(List<String> labels) {
        return new BaseAdapter() {
            public int getCount() { return labels.size(); }
            public Object getItem(int p) { return labels.get(p); }
            public long getItemId(int p) { return p; }
            public View getView(int p,View reused,ViewGroup parent) {
                LinearLayout row;
                if(reused instanceof LinearLayout) row=(LinearLayout)reused;
                else {
                    row=new LinearLayout(PlayerActivity.this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(television?18:20),dp(television?6:10),dp(television?18:20),dp(television?6:10)); row.setMinimumHeight(dp(television?52:60));
                    TextView icon=new TextView(PlayerActivity.this); icon.setGravity(Gravity.CENTER); icon.setTextSize(television?14:16); icon.setTextColor(television?Ui.TV_GOLD:Ui.ACCENT); icon.setTypeface(null,android.graphics.Typeface.BOLD);
                    icon.setBackground(Ui.shape(PlayerActivity.this,television?0x1AFFFFFF:0x26FFC21A,20,0)); row.addView(icon,new LinearLayout.LayoutParams(dp(television?34:40),dp(television?34:40)));
                    LinearLayout copy=new LinearLayout(PlayerActivity.this); copy.setOrientation(LinearLayout.VERTICAL); copy.setPadding(dp(16),0,0,0);
                    TextView label=new TextView(PlayerActivity.this); label.setTextSize(television?15:16); label.setTextColor(Ui.TEXT); copy.addView(label);
                    TextView hint=new TextView(PlayerActivity.this); hint.setTextSize(12); hint.setTextColor(Ui.MUTED); hint.setSingleLine(true); copy.addView(hint);
                    row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
                }
                String label=labels.get(p);
                ((TextView)row.getChildAt(0)).setText(optionIcon(label));
                LinearLayout copy=(LinearLayout)row.getChildAt(1); ((TextView)copy.getChildAt(0)).setText(label);
                String hint=optionHint(label); TextView hintView=(TextView)copy.getChildAt(1); hintView.setText(hint); hintView.setVisibility(hint.isEmpty()?View.GONE:View.VISIBLE);
                return row;
            }
        };
    }
    /** Reopens the current stream in place (same channel, live edge), like switching away and back but instantly. */
    private void reloadPlayback() {
        if(player==null) return;
        error.setVisibility(View.GONE);
        if(recovery!=null) recovery.retryNow(); else { player.stop(); if(!onDemand) player.seekToDefaultPosition(); player.prepare(); player.play(); }
        Toast.makeText(this,"Odświeżam obraz…",Toast.LENGTH_SHORT).show();
    }
    private static String optionIcon(String label) {
        switch(label) {
            case "Następny odcinek": return "»"; case "Poprzedni odcinek": return "«"; case "Lista odcinków": return "☰";
            case "Odśwież obraz": return "↻"; case "Ścieżka audio": return "♪"; case "Napisy": return "CC"; case "Odtwórz od początku": return "⟲"; case "Obraz w obrazie (PiP)": return "▣";
            case "Program TV i archiwum": return "☰"; case "Nagraj kanał do pliku": return "●"; case "Zatrzymaj nagrywanie": return "■";
            case "Cofnij o 30 sekund": return "30"; case "Głośność i jasność": return "☀"; case "Połączenie internetowe": return "⇅"; case "Informacje o odtwarzaniu": return "i"; default: return "•";
        }
    }
    private String optionHint(String label) {
        switch(label) {
            case "Informacje o odtwarzaniu": return "Pomiary: klatki, bufor, prędkość"; case "Odśwież obraz": return "Gdy obraz stanie lub dźwięk się rozjedzie"; case "Ścieżka audio": return "Język i lektor"; case "Napisy": return "Włącz, wyłącz lub zmień język";
            case "Odtwórz od początku": return onDemand?"Zacznij od pierwszej minuty":"Program TV i powtórki";
            case "Obraz w obrazie (PiP)": return "Oglądaj w małym oknie"; case "Program TV i archiwum": return "EPG i oglądanie od początku";
            case "Głośność i jasność": return "Suwaki dla tego odtwarzania"; case "Połączenie internetowe": return PlaybackSettings.weakInternet(this)?"Teraz: słabszy internet":"Teraz: standard";
            default: return "";
        }
    }
    /** The channel on the screen with everything its programme needs. */
    private Channel shownChannel() { return liveChannel().withLogo(getIntent().getStringExtra("logo")); }
    private void openPanel(boolean list) {
        if(panels==null || !resumed || isFinishing()) return; setLiveInfoVisible(false);
        if(list) { String group=getIntent().getStringExtra("navigation_group"); boolean scope=getIntent().getBooleanExtra("navigation_scope",false); panels.channels(shownChannel(),scope && group!=null?group:getIntent().getStringExtra("group")==null?"":getIntent().getStringExtra("group"),scope && getIntent().getBooleanExtra("navigation_favorites",false)); }
        else panels.guide(shownChannel());
    }
    /** Kept for "Oglądaj dalej" and the channels of the start page; passing through a channel does not count. */
    private final Runnable watching=() -> {
        if(url==null || isDestroyed()) return; String name=getIntent().getStringExtra("name"),kind=getIntent().getStringExtra("kind"); if(name==null || name.startsWith("Archiwum · ")) return;
        String logo=getIntent().getStringExtra("logo"),series=episode?getIntent().getStringExtra("series_title"):"",address=episode?getIntent().getStringExtra("episodes_series"):"",art=getIntent().getStringExtra("series_art");
        Channel plain=liveChannel(),seen=new Channel(name,url,plain.group(),plain.epgId(),episode?"episode":onDemand?"movie":"tv",plain.guideUrl(),plain.archiveDays(),plain.timezone()).withLogo(logo); LibraryStore.Watched entry=new LibraryStore.Watched(seen,series==null?"":series,address==null?"":address,art==null?"":art);
        try { guideWorker.execute(() -> { try { new LibraryStore(this).watched(entry); } catch(Exception ignored) { /* Only a convenience. */ } }); } catch(java.util.concurrent.RejectedExecutionException closing) { }
    };
    private void openGuide() {
        GuideDialog.open(this,liveChannel(),guideWorker,c -> {
            if(c.kind().equals("tv")) { if(player!=null) { player.seekToDefaultPosition(); player.play(); } return; }
            startActivity(new android.content.Intent(this,PlayerActivity.class).putExtra("television",television).putExtra("url",c.url()).putExtra("name",c.name()).putExtra("kind",c.kind()));
        });
    }
    private void enterPip() {
        if(player==null) return;
        if(android.os.Build.VERSION.SDK_INT<26 || !getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            Toast.makeText(this,"To urządzenie nie udostępnia PiP.",Toast.LENGTH_LONG).show(); return;
        }
        enteringPip=true; if(adjustments!=null) adjustments.dismissFeedback(); if(rotation!=null) rotation.disable();
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        try {
            boolean entered=enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16,9)).build());
            if(!entered) { enteringPip=false; updateFullscreen(); Toast.makeText(this,"Włącz zgodę Obraz w obrazie w ustawieniach aplikacji.",Toast.LENGTH_LONG).show(); }
        } catch(IllegalStateException | IllegalArgumentException e) { enteringPip=false; updateFullscreen(); Toast.makeText(this,"Nie można włączyć PiP. Sprawdź ustawienia aplikacji.",Toast.LENGTH_LONG).show(); }
    }
    @Override public void onPictureInPictureModeChanged(boolean inPip,Configuration config) {
        super.onPictureInPictureModeChanged(inPip,config); toolbar.setVisibility(inPip?View.GONE:View.VISIBLE); view.setUseController(!inPip && liveInfo==null);
        if(liveInfo!=null) setLiveInfoVisible(false);
        enteringPip=false; if(inPip && rotation!=null) rotation.disable();
        if(!inPip) { updateFullscreen(); revealLiveControls(); }
    }
    private void chooseRecording() {
        String path=android.net.Uri.parse(url).getPath();
        if(path==null || !path.endsWith(".ts")) { Toast.makeText(this,"Nagrywanie tej wersji obsługuje bezpośrednie kanały MPEG-TS.",Toast.LENGTH_LONG).show(); return; }
        if(android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},73);
        new Ui.Dialog(this).setTitle("Czas nagrania").setMessage("Nagranie otwiera dodatkowe połączenie do dostawcy. Wybierz czas i plik.")
            .setPositiveButton("Dalej",(dialog,which) -> new Ui.Dialog(this).setTitle("Maksymalny czas")
                .setItems(new String[]{"30 minut","60 minut","120 minut"},(d,index) -> {
                    recordingMinutes=new int[]{30,60,120}[index];
                    if(!requestRecordingFile(this,RECORD_FILE)) Toast.makeText(this,"System nie udostępnia wyboru pliku. Nagrywanie wymaga systemowego menedżera dokumentów.",Toast.LENGTH_LONG).show();
                }).show()).setNegativeButton("Anuluj",null).show();
    }
    static boolean requestRecordingFile(Activity activity,int request) {
        try {
            activity.startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("video/mp2t")
                .putExtra(android.content.Intent.EXTRA_TITLE,"TV-"+System.currentTimeMillis()+".ts"),request);
            return true;
        } catch(android.content.ActivityNotFoundException | SecurityException unavailable) { return false; }
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data) {
        super.onActivityResult(request,result,data);
        if(request==RECORD_FILE && result==RESULT_OK && data!=null && data.getData()!=null) {
            try {
                android.content.Intent service=new android.content.Intent(this,RecordingService.class).setData(data.getData())
                    .putExtra("url",url).putExtra("name",getIntent().getStringExtra("name")).putExtra("minutes",recordingMinutes);
                if(android.os.Build.VERSION.SDK_INT>=26) startForegroundService(service); else startService(service); Toast.makeText(this,"Rozpoczynam nagrywanie. Zatrzymasz je w Opcjach lub powiadomieniu.",Toast.LENGTH_LONG).show();
            } catch(RuntimeException e) { Toast.makeText(this,"Nie można uruchomić nagrywania. Sprawdź uprawnienia i plik.",Toast.LENGTH_LONG).show(); }
        }
    }
    @Override protected void onResume() { super.onResume(); resumed=true; if(!isInPictureInPictureMode()) { updateFullscreen(); revealLiveControls(); } }
    @Override protected void onPause() { resumed=false; infoHandler.removeCallbacks(hideInfo); if(panels!=null) panels.close(); if(adjustments!=null) adjustments.dismissFeedback(); saveWatchProgress(); if(rotation!=null) rotation.disable(); super.onPause(); }
    @Override protected void onStart() { super.onStart(); startPlayback(); }
    private void startPlayback() { startPlayback(null); }
    private void startPlayback(ExoPlayer reusable) {
        if(url==null) return;
        if(player!=null) return;
        if(television) { infoHandler.removeCallbacks(watching); infoHandler.postDelayed(watching,6000); }
        String token=getIntent().getStringExtra("playback_handoff"); getIntent().removeExtra("playback_handoff");
        PlaybackHandoff.Transfer transfer=!onDemand?PlaybackHandoff.take(token,url):null;
        if(reusable!=null) { player=reusable; GuideRepository.get(this).streamStarted(liveChannel()); streamObserved=true; }
        else if(transfer!=null) { player=transfer.player(); streamObserved=true; }
        else {
            android.content.Context playbackContext=!television && !onDemand?getApplicationContext():this;
            ExoPlayer.Builder builder=new ExoPlayer.Builder(playbackContext,PlaybackAudio.renderers(this));
            builder.setLoadControl(PlaybackSettings.loadControl(this,!onDemand));
            builder.setMediaSourceFactory(PlaybackNetwork.sources(this,onDemand?null:liveChannel()));
            if(television || !onDemand) builder.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true).setHandleAudioBecomingNoisy(true);
            player=builder.build();
            GuideRepository.get(this).streamStarted(liveChannel()); streamObserved=true;
        }
        player.setTrackSelectionParameters(PlaybackTracks.start(this,onDemand,PlaybackSettings.tracks(this,player.getTrackSelectionParameters())));
        if(television) player.setTrackSelectionParameters(PlaybackAudio.tracks(this,player.getTrackSelectionParameters()));
        final ExoPlayer current=player; view.setPlayer(arrows()?channelControls(player):player);
        if(arrows()) describeChannelButtons();
        playbackListener=new Player.Listener() {
            @Override public void onTracksChanged(Tracks tracks) { if(player!=current) return; PlaybackTracks.apply(PlayerActivity.this,onDemand,current); if(liveInfo!=null) liveInfo.audio(PlaybackAudio.description(tracks)); }
            @Override public void onIsPlayingChanged(boolean playing) {
                if(player!=current || !onDemand) return;
                infoHandler.removeCallbacks(allowVodRenewal);
                // A minute of real playback gives the next refusal the whole patient schedule again.
                if(playing && vodSessionAttempts>0) infoHandler.postDelayed(allowVodRenewal,60000);
            }
            @Override public void onPlayWhenReadyChanged(boolean ready,int reason) {
                if(player!=current) return;
                if(!ready) infoHandler.removeCallbacks(renewVod); // paused: no reopening behind the viewer's back
                if(!onDemand) return;
                infoHandler.removeCallbacks(releasePausedVod);
                if(ready) {
                    if(vodReleased && current.getPlaybackState()==Player.STATE_IDLE && current.getPlayerError()==null) current.prepare();
                    vodReleased=false;
                } // paused films keep their connection: VodStreamBuffer trickles it so the provider never drops it
            }
            @Override public void onPlayerError(PlaybackException e) {
                if(player!=current) return;
                if(recovery!=null && recovery.handles(e)) return; // reconnecting silently; the picture comes back by itself
                message.setText((StreamStart.unsupported(e)?StreamStart.explain(android.net.Uri.parse(url)):"Nie można odtworzyć materiału. Sprawdź internet, dostępność źródła lub kodeki urządzenia.")+"\nKod: "+e.getErrorCodeName());
                retry.setText("Spróbuj ponownie");
                error.setVisibility(View.VISIBLE);
                if(onDemand && current.getPlayWhenReady() && httpStatus(e)==458) {
                    infoHandler.removeCallbacks(renewVod); infoHandler.removeCallbacks(allowVodRenewal);
                    if(current.getContentPosition()>0) saveWatchProgress();
                    if(vodSessionAttempts<VOD_SESSION_WAITS_MS.length) {
                        vodSessionDue=android.os.SystemClock.elapsedRealtime()+VOD_SESSION_WAITS_MS[vodSessionAttempts++];
                        renewVod.run();
                    } else {
                        message.setText("Serwer dostawcy nadal odrzuca połączenie (HTTP 458). Jeśli to konto ogląda coś na innym urządzeniu, "
                            +"zatrzymaj tam odtwarzanie i wybierz „Spróbuj ponownie”. Miejsce w filmie jest zapamiętane.");
                    }
                }
            }
        }; player.addListener(playbackListener); if(transfer!=null) PlaybackTracks.apply(this,onDemand,player);
        recovery=new PlaybackRecovery(player,!onDemand,text -> {
            if(player!=current) return;
            message.setText(text); error.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
        });
        if(transfer!=null) return;
        MediaItem.Builder item=new MediaItem.Builder().setUri(url);
        String path=android.net.Uri.parse(url).getPath();
        if(path!=null && path.endsWith(".ts")) item.setMimeType(MimeTypes.VIDEO_MP2T);
        player.setMediaSource(PlaybackNetwork.sources(this,onDemand?null:liveChannel()).createMediaSource(item.build()));
        if(onDemand) player.seekTo(position); else player.seekToDefaultPosition(); player.prepare(); player.play();
        if(onDemand && position>5000) Toast.makeText(this,"Wznawiam oglądanie. Od początku: Opcje.",Toast.LENGTH_LONG).show();
    }
    @Override public void finish() {
        if(!onDemand && player!=null && getIntent().getBooleanExtra("return_preview",false)) {
            closeRecovery(); ExoPlayer transferring=player; view.setPlayer(null); if(playbackListener!=null) transferring.removeListener(playbackListener); player=null; streamObserved=false;
            String token=PlaybackHandoff.offer(this,transferring,liveChannel());
            setResult(RESULT_OK,new android.content.Intent().putExtras(getIntent().getExtras()).putExtra("url",url).putExtra("playback_handoff",token));
        }
        super.finish();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code=event.getKeyCode();
        if(panels!=null && panels.open()) {
            if(code==KeyEvent.KEYCODE_CHANNEL_UP || code==KeyEvent.KEYCODE_CHANNEL_DOWN || code==KeyEvent.KEYCODE_MENU || code==KeyEvent.KEYCODE_MEDIA_STOP) { if(event.getAction()==KeyEvent.ACTION_DOWN) return true; panels.close(); }
            else if(code!=KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && code!=KeyEvent.KEYCODE_MEDIA_PLAY && code!=KeyEvent.KEYCODE_MEDIA_PAUSE) return panels.key(event) || super.dispatchKeyEvent(event);
        }
        if(episodes!=null && (code==KeyEvent.KEYCODE_CHANNEL_UP || code==KeyEvent.KEYCODE_CHANNEL_DOWN || code==KeyEvent.KEYCODE_MEDIA_NEXT || code==KeyEvent.KEYCODE_MEDIA_PREVIOUS)) {
            if(event.getAction()==KeyEvent.ACTION_UP && !event.isCanceled()) changeEpisode(code==KeyEvent.KEYCODE_CHANNEL_UP || code==KeyEvent.KEYCODE_MEDIA_NEXT?1:-1);
            return true;
        }
        if(television && !onDemand && (code==KeyEvent.KEYCODE_CHANNEL_UP || code==KeyEvent.KEYCODE_CHANNEL_DOWN || code==KeyEvent.KEYCODE_DPAD_UP || code==KeyEvent.KEYCODE_DPAD_DOWN || code==KeyEvent.KEYCODE_MEDIA_NEXT || code==KeyEvent.KEYCODE_MEDIA_PREVIOUS)) {
            if(event.getAction()==KeyEvent.ACTION_UP && !event.isCanceled()) changeChannel(code==KeyEvent.KEYCODE_CHANNEL_UP || code==KeyEvent.KEYCODE_DPAD_UP || code==KeyEvent.KEYCODE_MEDIA_NEXT?1:-1);
            return true;
        }
        // Fire TV remotes deliver Menu to whichever view holds focus, so handle it here instead of relying on onKeyUp.
        // During live TV Up/Down change the channel, Left opens the bouquets with their channels and Right the programme.
        if(television && (code==KeyEvent.KEYCODE_MENU || code==KeyEvent.KEYCODE_SETTINGS || liveInfo!=null && (code==KeyEvent.KEYCODE_DPAD_RIGHT || code==KeyEvent.KEYCODE_DPAD_LEFT || code==KeyEvent.KEYCODE_GUIDE))) {
            if(event.getAction()==KeyEvent.ACTION_UP && !event.isCanceled()) { if(panels!=null && code==KeyEvent.KEYCODE_DPAD_LEFT) openPanel(true); else if(panels!=null && (code==KeyEvent.KEYCODE_DPAD_RIGHT || code==KeyEvent.KEYCODE_GUIDE)) openPanel(false); else showOptions(); }
            return true;
        }
        if(liveInfo!=null && (code==KeyEvent.KEYCODE_MEDIA_REWIND || code==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)) {
            if(event.getAction()==KeyEvent.ACTION_UP && !event.isCanceled() && player!=null && player.isCurrentMediaItemSeekable())
                player.seekTo(Math.max(0,player.getCurrentPosition()+(code==KeyEvent.KEYCODE_MEDIA_REWIND?-10000:10000)));
            return true;
        }
        if(liveInfo!=null && (code==KeyEvent.KEYCODE_DPAD_CENTER || code==KeyEvent.KEYCODE_ENTER || code==KeyEvent.KEYCODE_INFO)) {
            if(event.getAction()==KeyEvent.ACTION_UP && !event.isCanceled()) { if(code!=KeyEvent.KEYCODE_INFO && liveInfo.getVisibility()==View.VISIBLE) setLiveInfoVisible(false); else showLiveInfo(); }
            return true;
        }
        if(television && (code==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || code==KeyEvent.KEYCODE_MEDIA_PLAY || code==KeyEvent.KEYCODE_MEDIA_PAUSE || code==KeyEvent.KEYCODE_MEDIA_STOP)) {
            // Consume DOWN as well as UP before the window can send it to another media app.
            if(event.getAction()==KeyEvent.ACTION_UP && !event.isCanceled()) {
                if(code==KeyEvent.KEYCODE_MEDIA_STOP) finish();
                else if(player!=null) {
                    if(code==KeyEvent.KEYCODE_MEDIA_PAUSE || (code==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && player.getPlayWhenReady())) player.pause();
                    else player.play();
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    @Override public boolean onKeyUp(int code,KeyEvent event) {
        if(television && code==KeyEvent.KEYCODE_MENU) { showOptions(); return true; }
        if(television && code==KeyEvent.KEYCODE_INFO && !onDemand) { openGuide(); return true; }
        return super.onKeyUp(code,event);
    }
    private void chooseTrack(int type) {
        if(player==null) return; boolean text=type==C.TRACK_TYPE_TEXT; List<PlaybackTracks.Row> rows=PlaybackTracks.rows(player.getCurrentTracks(),type);
        if(rows.isEmpty()) { Toast.makeText(this,Ui.tr(text?"Ten materiał nie ma napisów.":"Źródło nie udostępnia ścieżek dźwięku."),Toast.LENGTH_LONG).show(); return; }
        String[] labels=new String[rows.size()+1]; labels[0]=text?"Wyłącz napisy":"Automatycznie"; int checked=0;
        for(int i=0;i<rows.size();i++) { labels[i+1]=rows.get(i).label(); if(rows.get(i).selected() && (text || !PlaybackTracks.chosen(this,onDemand,type).isEmpty())) checked=i+1; }
        new Ui.Dialog(this).setTitle(text?"Napisy":"Ścieżka audio").setSingleChoiceItems(labels,checked,(dialog,index) -> {
            dialog.dismiss(); PlaybackTracks.Row row=index==0?null:rows.get(index-1); PlaybackTracks.choose(this,onDemand,type,row==null?"":row.key()); if(player==null) return;
            TrackSelectionParameters next=PlaybackTracks.select(player.getTrackSelectionParameters(),type,row); if(!text && row==null) next=next.buildUpon().setPreferredAudioLanguages().build(); player.setTrackSelectionParameters(next);
        }).setNegativeButton("Zamknij",null).show();
    }
    private void saveWatchProgress() {
        if(player!=null && onDemand) { long at=player.getCurrentPosition(),duration=player.getDuration(); WatchProgress.save(this,url,at,duration,player.getPlaybackState()==Player.STATE_ENDED || (duration>0 && at>=duration-2000)); }
    }
    @Override protected void onStop() {
        if(player!=null && !isInPictureInPictureMode()) {
            position=onDemand?player.getCurrentPosition():0;
            long duration=player.getDuration();
            boolean completed=player.getPlaybackState()==Player.STATE_ENDED || (duration>0 && position>=duration-2000);
            if(onDemand) WatchProgress.save(this,url,position,duration,completed);
            if(completed) position=0;
            if(onDemand) getPreferences(MODE_PRIVATE).edit().putLong(bookmark,position).apply();
            closeRecovery(); view.setPlayer(null); player.release(); player=null; stopStreamObservation();
        }
        super.onStop();
    }
    @Override protected void onDestroy() {
        infoHandler.removeCallbacksAndMessages(null);
        if(adjustments!=null) adjustments.dismissFeedback();
        if(player!=null) { saveWatchProgress(); closeRecovery(); view.setPlayer(null); player.release(); player=null; }
        stopStreamObservation();
        if(rotation!=null) rotation.disable(); guideWorker.shutdown(); if(onDemand && isFinishing()) VodStreamBuffer.release(android.net.Uri.parse(url)); // the downloaded film and its connection end with the player
        super.onDestroy();
    }
    private void stopStreamObservation() { if(streamObserved) { GuideRepository.get(this).streamStopped(liveChannel()); streamObserved=false; } }
    private void closeRecovery() {
        infoHandler.removeCallbacks(renewVod); infoHandler.removeCallbacks(allowVodRenewal); infoHandler.removeCallbacks(releasePausedVod);
        vodSessionAttempts=0; vodReleased=false;
        if(recovery!=null) { recovery.close(); recovery=null; }
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        if(adjustments!=null) adjustments.save(out);
        if((!onDemand || episode) && getIntent().getExtras()!=null) out.putBundle("live_channel",new Bundle(getIntent().getExtras()));
        out.putLong("position",player==null?position:player.getCurrentPosition()); out.putBoolean("fullscreen",fullscreen); super.onSaveInstanceState(out);
    }
}



