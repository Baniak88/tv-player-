package pl.tvplayer;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.Display;
import android.widget.Toast;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

final class PlaybackDiagnosticActions {
    static final String LABEL="Diagnostyka odtwarzania";
    private static final int CREATE_REPORT=174;

    static void show(Activity activity,Runnable sample) {
        boolean capturing=PlaybackDiagnostics.isCapturing();
        ArrayList<String> options=new ArrayList<>();
        options.add(capturing?"Zatrzymaj zbieranie logów":"Włącz zbieranie logów");
        if(capturing) options.add("Oznacz problem");
        if(PlaybackDiagnostics.hasReport()) options.add("Zapisz raport .txt");
        new Ui.Dialog(activity).setTitle(LABEL+(capturing?" · aktywna":""))
            .setItems(options.toArray(new String[0]),(dialog,index) -> {
                String selected=options.get(index);
                if(selected.equals("Oznacz problem")) {
                    symptoms(activity,sample);
                } else if(selected.equals("Zapisz raport .txt")) {
                    createReport(activity);
                } else if(capturing) {
                    PlaybackDiagnostics.stop();
                    toast(activity,"Logi zatrzymane. Możesz zapisać raport.");
                } else {
                    PlaybackDiagnostics.start();
                    recordDisplay(activity);
                    sample.run();
                    toast(activity,"Logi włączone. Odtwórz problem, a potem zapisz raport.");
                }
            }).setNegativeButton("Zamknij",null).show();
    }

    private static void symptoms(Activity activity,Runnable sample) {
        PlaybackDiagnostics.Symptom[] symptoms=PlaybackDiagnostics.Symptom.values();
        new Ui.Dialog(activity).setTitle("Co dzieje się z obrazem?")
            .setItems(new String[]{"Obraz drży","Obraz się zawiesił","Czarny ekran, dźwięk dalej gra"},(dialog,index) -> {
                PlaybackDiagnostics.mark(symptoms[index]);
                recordDisplay(activity);
                sample.run();
                toast(activity,"Zdarzenie zapisane w logach.");
            }).setNegativeButton("Anuluj",null).show();
    }

    static void recordDisplay(Activity activity) {
        if(!PlaybackDiagnostics.isCapturing()) return;
        Display display=activity.getWindow().getDecorView().getDisplay();
        if(display!=null) PlaybackDiagnostics.display(display.getRefreshRate(),display.getRotation(),PlaybackSettings.weakInternet(activity));
        PlaybackDiagnostics.tsReading(PlaybackNetwork.usesTsDelimiters(activity));
    }

    private static void createReport(Activity activity) {
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"OKTV-diagnostyka.txt");
        try {
            activity.startActivityForResult(intent,CREATE_REPORT);
        } catch(ActivityNotFoundException | SecurityException unavailable) {
            toast(activity,"System nie udostępnia wyboru pliku.");
        }
    }

    static boolean handleResult(Activity activity,int request,int result,Intent data) {
        if(request!=CREATE_REPORT) return false;
        if(result!=Activity.RESULT_OK || data==null || data.getData()==null) return true;
        if(!PlaybackDiagnostics.hasReport()) {
            toast(activity,"Brak logów do zapisania.");
            return true;
        }
        Uri destination=data.getData();
        String report=PlaybackDiagnostics.snapshot();
        android.content.Context context=activity.getApplicationContext();
        new Thread(() -> {
            String message;
            try(OutputStream output=context.getContentResolver().openOutputStream(destination,"wt")) {
                if(output==null) throw new IOException("No output stream");
                output.write(report.getBytes(StandardCharsets.UTF_8));
                message="Raport zapisany.";
            } catch(IOException | SecurityException failure) {
                message="Nie udało się zapisać raportu.";
            }
            String resultMessage=message;
            activity.runOnUiThread(() -> toast(context,resultMessage));
        },"oktv-diagnostic-export").start();
        return true;
    }

    private static void toast(android.content.Context context,String text) {
        Toast.makeText(context,text,Toast.LENGTH_SHORT).show();
    }
}
