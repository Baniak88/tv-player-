package pl.tvplayer;

import android.app.Activity;
import android.content.Context;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory;

/** Playback settings for progressive MPEG-TS on Android and Fire OS. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class PlaybackTs {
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

    static ExtractorsFactory create(Context context,boolean live) {
        boolean delimiters=live && usesTsDelimiters(context);
        if(live) PlaybackDiagnostics.tsReading(delimiters);
        return delimiters
            ?new DefaultExtractorsFactory().setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)
            :PlaybackExtractors.create();
    }
}
