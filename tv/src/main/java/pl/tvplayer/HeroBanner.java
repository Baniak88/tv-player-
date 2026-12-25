package pl.tvplayer;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.*;

/** The selected title above the shelves, on the open backdrop. It stays in place while the rows scroll. */
final class HeroBanner extends LinearLayout {
    private final TextView eyebrow,title,subtitle;
    HeroBanner(Context context,boolean compact) {
        super(context); setOrientation(VERTICAL); setGravity(Gravity.CENTER_VERTICAL); setPadding(Ui.dp(context,8),0,Ui.dp(context,8),0);
        eyebrow=Ui.text(context,"Z TWOJEJ BIBLIOTEKI",12,Ui.TV_GOLD); eyebrow.setTypeface(null,Typeface.BOLD); eyebrow.setLetterSpacing(.1f); eyebrow.setSingleLine(true); addView(eyebrow);
        title=Ui.text(context,"",compact?26:34,Ui.TEXT); title.setTypeface(null,Typeface.BOLD); title.setSingleLine(true); title.setEllipsize(TextUtils.TruncateAt.END); title.setShadowLayer(Ui.dp(context,6),0,Ui.dp(context,1),0x66000000); addView(title);
        subtitle=Ui.text(context,"",15,0xFFC6D0D4); subtitle.setSingleLine(true); subtitle.setEllipsize(TextUtils.TruncateAt.END); addView(subtitle);
    }
    /** First run, nothing to browse yet: only what to do next. */
    void welcome() { show("Dodaj swoje źródło","Opcje → Źródło → Dodaj przez telefon"); eyebrow.setVisibility(GONE); }
    void show(String name,String about) { eyebrow.setVisibility(VISIBLE); title.setText(name); subtitle.setText(about); subtitle.setVisibility(about.isEmpty()?GONE:VISIBLE); }
}
