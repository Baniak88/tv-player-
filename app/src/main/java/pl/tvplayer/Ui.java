package pl.tvplayer;

import android.content.Context;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.widget.Button;
import android.widget.TextView;
import android.view.View;

/** OKTV palette: near-black slate surfaces, white text and one warm yellow accent. */
final class Ui {
    static final String APP_NAME = "OKTV Player", BRAND = "OKTV";
    // Desaturated slate rather than navy: on backlit LED TVs dark blue glows as a bright blue sheet.
    // The TV app has its own deep navy, the same as on Samsung: near black at the bottom, blue only in the glow at the top.
    static final boolean NAVY = BuildConfig.NAVY;
    static final int BG = NAVY ? 0xFF040912 : 0xFF0A0E10, SURFACE = NAVY ? 0xFF0F2136 : 0xFF162024, SURFACE_HIGH = NAVY ? 0xFF1B334B : 0xFF243238, BORDER = NAVY ? 0xFF35506B : 0xFF3A4A51,
        TEXT = NAVY ? 0xFFF6FAFE : 0xFFF4F6F7, SOFT = NAVY ? 0xFFD5E4EF : 0xFFC3CDD1, MUTED = NAVY ? 0xFFADC0D2 : 0xFFABB7BC, FAINT = NAVY ? 0xFF7C92A8 : 0xFF75838A,
        ON_ACCENT = NAVY ? 0xFF10140C : 0xFF14181A, ACCENT = NAVY ? 0xFFFFCE45 : 0xFFFFC21A,
        HIGHLIGHT = 0xFF35D0FF, STAR = 0xFFFFC53D, DANGER = 0xFFFF6B6B;
    /** Opaque fallbacks of the glass look for places without a backdrop. */
    static final int TV_CARD = NAVY ? 0xFF102034 : 0xFF172125, TV_LINE = NAVY ? 0xFF2C4359 : 0xFF33434A;
    /** Selection and accent colours of the chosen theme (see DisplaySettings). */
    static int TV_SELECT = NAVY ? 0xFF1F4566 : 0xFF3B6879, TV_GOLD = ACCENT;
    /** English interface (DisplaySettings); Polish is the default and the source language. */
    static volatile boolean english;
    private static final int R_SOURCE = 0x7f0a0ff0, R_SHOWN = 0x7f0a0ff1;
    private Ui() { }
    /** The darkest background colour with the given opacity, for fades over pictures. */
    static int shade(int alpha) { return alpha << 24 | (NAVY ? 0x050F1C : 0x0A0E10); }

    static boolean television(Context context) {
        return (context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_TYPE_MASK) == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
            || context.getPackageManager().hasSystemFeature("android.software.leanback");
    }
    static String tr(String text) { return english ? Translations.english(text) : text; }

    /** Translates every label in a window and keeps doing so as screens change; a no-op in Polish. */
    static void localize(View root) {
        if (!english || root == null) return;
        translateTree(root);
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> translateTree(root));
    }
    private static void translateTree(View view) {
        if (view instanceof android.widget.EditText) return;
        if (view instanceof TextView) {
            TextView label = (TextView) view; CharSequence current = label.getText();
            if (current != null && current.length() > 0) {
                String text = current.toString();
                if (!text.equals(label.getTag(R_SHOWN))) { String translated = Translations.english(text); label.setTag(R_SOURCE, text); label.setTag(R_SHOWN, translated); if (!translated.equals(text)) label.setText(translated); }
            }
            CharSequence description = view.getContentDescription();
            if (description != null) { String translated = Translations.english(description.toString()); if (!translated.contentEquals(description)) view.setContentDescription(translated); }
        }
        if (view instanceof android.view.ViewGroup) { android.view.ViewGroup group = (android.view.ViewGroup) view; for (int i = 0; i < group.getChildCount(); i++) translateTree(group.getChildAt(i)); }
    }

    /** AlertDialog builder that translates its texts and list rows when English is chosen. */
    static final class Dialog extends android.app.AlertDialog.Builder {
        Dialog(Context context) { super(context, television(context) ? R.style.AppDialog : 0); }
        Dialog(Context context, int theme) { super(context, theme); }
        @Override public Dialog setTitle(CharSequence title) { super.setTitle(title == null ? null : tr(title.toString())); return this; }
        @Override public Dialog setMessage(CharSequence message) { super.setMessage(message == null ? null : tr(message.toString())); return this; }
        @Override public Dialog setItems(CharSequence[] items, android.content.DialogInterface.OnClickListener listener) { super.setItems(translated(items), listener); return this; }
        @Override public Dialog setSingleChoiceItems(CharSequence[] items, int checked, android.content.DialogInterface.OnClickListener listener) { super.setSingleChoiceItems(translated(items), checked, listener); return this; }
        @Override public Dialog setPositiveButton(CharSequence text, android.content.DialogInterface.OnClickListener listener) { super.setPositiveButton(text == null ? null : tr(text.toString()), listener); return this; }
        @Override public Dialog setNegativeButton(CharSequence text, android.content.DialogInterface.OnClickListener listener) { super.setNegativeButton(text == null ? null : tr(text.toString()), listener); return this; }
        @Override public Dialog setNeutralButton(CharSequence text, android.content.DialogInterface.OnClickListener listener) { super.setNeutralButton(text == null ? null : tr(text.toString()), listener); return this; }
        @Override public android.app.AlertDialog create() {
            android.app.AlertDialog dialog = super.create();
            // Every dialog is the same dark card (Fire OS would otherwise use its light style on TV), and the selected row is unmistakable with a remote.
            if (dialog.getListView() != null) { dialog.getListView().setSelector(new android.graphics.drawable.InsetDrawable(Look.cursor(getContext(), 14, 0x33FFFFFF), dp(getContext(), 10), 0, dp(getContext(), 10), 0)); dialog.getListView().setDrawSelectorOnTop(false); dialog.getListView().setPadding(0, dp(getContext(), 8), 0, dp(getContext(), 4)); dialog.getListView().setClipToPadding(false); }
            // One comfortable width everywhere: a phone's full width, but never a sheet across a whole TV or tablet.
            if (dialog.getWindow() != null) { dialog.getWindow().getDecorView(); dialog.getWindow().setLayout(dialogWidth(getContext(), 560), android.view.ViewGroup.LayoutParams.WRAP_CONTENT); }
            if (english) dialog.setOnShowListener(d -> { if (dialog.getWindow() != null) localize(dialog.getWindow().getDecorView()); });
            return dialog;
        }
        private static CharSequence[] translated(CharSequence[] items) { if (!english || items == null) return items; CharSequence[] copy = new CharSequence[items.length]; for (int i = 0; i < items.length; i++) copy[i] = items[i] == null ? null : Translations.english(items[i].toString()); return copy; }
    }

    /** Window width for a card of the given size; the dialog background adds a 16 dp margin on every side. */
    static int dialogWidth(Context context, int card) { return Math.min(context.getResources().getDisplayMetrics().widthPixels, dp(context, card + 32)); }
    /** Keeps a single field aligned with the dialog's title. */
    static View inset(View field) {
        android.widget.FrameLayout box = new android.widget.FrameLayout(field.getContext()); int side = dp(field.getContext(), 22); box.setPadding(side, dp(field.getContext(), 8), side, dp(field.getContext(), 4)); box.addView(field, new android.widget.FrameLayout.LayoutParams(-1, -2)); return box;
    }
    /** Shows a drawn icon while the button keeps its own text for screen readers and remote services. */
    static void glyph(Button button, int kind, int size, int color) {
        button.setTextSize(1); button.setTextColor(0); button.setForeground(new NavIcon(kind, dp(button.getContext(), size), color)); button.setForegroundGravity(android.view.Gravity.CENTER);
    }
    static int dp(Context c, float n) { return Math.round(n * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable shape(Context c, int color, float radius, int border) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(c, radius));
        if (border != 0) d.setStroke(Math.max(1, dp(c, 1)), border);
        return d;
    }

    /** Background with pressed and focused (TV remote) feedback. */
    static Drawable touch(Context c, int color, float radius, int border) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, shape(c, lighter(color), radius, border == 0 ? 0 : lighter(border)));
        states.addState(new int[]{android.R.attr.state_focused}, Look.frame(c, radius, color));
        states.addState(new int[]{}, shape(c, color, radius, border));
        return states;
    }

    static int lighter(int color) {
        if (Color.alpha(color) == 0) return 0x1FFFFFFF;
        return Color.rgb(Math.min(255, Color.red(color) + 22), Math.min(255, Color.green(color) + 22), Math.min(255, Color.blue(color) + 24));
    }

    static TextView text(Context c, String value, float size, int color) {
        TextView t = new TextView(c); t.setText(value); t.setTextSize(size); t.setTextColor(color); return t;
    }

    static Button button(Context c, String label) {
        Button b = new Button(c); b.setText(label); b.setTextSize(14); b.setAllCaps(false); b.setStateListAnimator(null);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(dp(c, 48)); b.setMinimumHeight(dp(c, 48));
        b.setPadding(dp(c, 12), 0, dp(c, 12), 0); style(b, false); return b;
    }

    /** Selected = light pill with dark text; otherwise quiet text on the surface. */
    static void style(Button b, boolean selected) {
        Context c = b.getContext();
        b.setTextColor(buttonColors(selected ? ON_ACCENT : MUTED));
        b.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        b.setBackground(touch(c, selected ? ACCENT : 0x00000000, 20, 0));
    }

    static void primary(Button b) {
        b.setTextColor(buttonColors(ON_ACCENT)); b.setTypeface(null, android.graphics.Typeface.BOLD);
        b.setBackground(touch(b.getContext(), ACCENT, 26, 0));
    }

    /** Secondary action: outlined pill on a raised surface, clearly a button but quieter than primary. */
    static void secondary(Button b) {
        b.setTextColor(buttonColors(TEXT)); b.setTypeface(null, android.graphics.Typeface.BOLD);
        b.setBackground(touch(b.getContext(), SURFACE_HIGH, 26, BORDER));
    }

    /** Pill buttons of the detail pages: accent for the main action, glass for the rest, solid white for the remote's focus. */
    static void televisionButton(Button button,boolean primary) {
        Context context=button.getContext(); Drawable focused=shape(context,0xFFFFFFFF,26,0); if(primary) ((GradientDrawable)focused).setStroke(dp(context,3),TV_GOLD);
        if(NAVY) focused=Look.ring(context,26,shape(context,primary?TV_GOLD:0x40FFFFFF,22,0));
        button.setBackground(Look.states(focused,shape(context,primary?Look.mix(TV_GOLD,0xFFFFFFFF,.35f):0x59FFFFFF,26,0),primary?shape(context,TV_GOLD,26,0):Look.glass(context,26)));
        button.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{android.R.attr.state_focused},new int[]{}},new int[]{FAINT,NAVY && !primary?TEXT:ON_ACCENT,primary?ON_ACCENT:TEXT}));
        button.setTypeface(null,android.graphics.Typeface.BOLD); button.setFocusable(true); /* on a touch screen nothing should look selected before it is tapped */ button.setFocusableInTouchMode(context.getResources().getConfiguration().touchscreen==android.content.res.Configuration.TOUCHSCREEN_NOTOUCH);
    }

    /** Small tinted tag-style button (e.g. EPG in channel rows). */
    static void chip(Button b) {
        b.setTextColor(buttonColors(ACCENT)); b.setTypeface(null, android.graphics.Typeface.BOLD);
        b.setBackground(touch(b.getContext(), 0x26FFC21A, 14, 0));
    }

    static void ghost(Button b, int textColor) {
        b.setTextColor(buttonColors(textColor)); b.setTypeface(null, android.graphics.Typeface.NORMAL);
        b.setBackground(touch(b.getContext(), 0x00000000, 24, 0));
    }

    private static ColorStateList buttonColors(int enabled) { return new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{FAINT,enabled}); }
    static LinearLayout detailBar(Context context,String section,Runnable back) {
        LinearLayout bar=new LinearLayout(context); bar.setGravity(Gravity.CENTER_VERTICAL); bar.setPadding(dp(context,8),dp(context,2),dp(context,16),dp(context,2)); bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{shade(0xF5),shade(0xE0),shade(0)})); bar.setClickable(true);
        Button arrow=button(context,"‹"); ghost(arrow,TEXT); glyph(arrow,NavIcon.BACK,18,TEXT); arrow.setContentDescription(section.equals("Seriale")?"Wróć do seriali":"Wróć do filmów"); arrow.setOnClickListener(v -> back.run()); bar.addView(arrow,new LinearLayout.LayoutParams(dp(context,48),dp(context,48)));
        TextView title=text(context,section,16,TEXT); bar.addView(title,new LinearLayout.LayoutParams(0,-2,1)); TextView brand=text(context,BRAND,14,TEXT); brand.setTypeface(null,android.graphics.Typeface.BOLD); android.text.SpannableString logo=new android.text.SpannableString(BRAND); logo.setSpan(new android.text.style.ForegroundColorSpan(TV_GOLD),0,2,0); brand.setText(logo); bar.addView(brand); return bar;
    }
    /** "1 kanał", "3 kanały", "5 kanałów", "22 kanały", "1 000 kanałów": Polish plural forms. */
    static String counted(int n,String one,String few,String many) {
        int tens=Math.abs(n)%100,units=Math.abs(n)%10;
        String word=n==1?one:units>=2 && units<=4 && (tens<12 || tens>14)?few:many;
        return count(n)+" "+word;
    }
    static String count(int n) {
        return String.format(new java.util.Locale("pl", "PL"), "%,d", n).replace(',', ' ').replace('.', ' ');
    }
}

