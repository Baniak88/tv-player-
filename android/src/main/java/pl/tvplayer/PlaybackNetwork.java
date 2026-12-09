package pl.tvplayer;

import android.app.Activity;
import android.content.Context;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory;

/** Android transport; the Fire Stick keeps its original PlaybackNetwork implementation. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class PlaybackNetwork {
    static final String TS_LABEL="Odczyt MPEG-TS";

    static boolean usesTsDelimiters(Context context) {
        return context.getSharedPreferences("playback-network",Context.MODE_PRIVATE).getBoolean("ts-delimiters",false);
    }

    static void chooseTsReading(Activity activity,Runnable changed) {
        boolean previous=usesTsDelimiters(activity);
        new Ui.Dialog(activity).setTitle(TS_LABEL)
            .setSingleChoiceItems(new String[]{"Dotychczasowy","Według znaczników strumienia"},previous?1:0,(dialog,index) -> {
                dialog.dismiss();
                boolean delimiters=index==1;
                if(delimiters==previous) return;
                activity.getSharedPreferences("playback-network",Context.MODE_PRIVATE)
                    .edit().putBoolean("ts-delimiters",delimiters).apply();
                changed.run();
            }).setNegativeButton("Zamknij",null).show();
    }

    static DefaultMediaSourceFactory sources(Context context,Channel live) {
        DefaultDataSource.Factory upstream=new DefaultDataSource.Factory(context.getApplicationContext(),AndroidHttpSource::new);
        // Films and episodes: seeking forward keeps the single connection the provider allows (see SeekReuseDataSource).
        DataSource.Factory media = () -> new SeekReuseDataSource(upstream.createDataSource());
        if (live != null) {
            GuideRepository guide = GuideRepository.get(context);
            media = () -> new EitDataSource(upstream.createDataSource(), live, guide);
        }
        boolean delimiters=live!=null && usesTsDelimiters(context);
        if(live!=null) PlaybackDiagnostics.tsReading(delimiters);
        ExtractorsFactory extractors=delimiters
            ?new DefaultExtractorsFactory().setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)
            :PlaybackExtractors.create();
        return new DefaultMediaSourceFactory(media,extractors).setLoadErrorHandlingPolicy(new AndroidLoadErrorPolicy(live==null));
    }
}
