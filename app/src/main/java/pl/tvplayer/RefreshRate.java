package pl.tvplayer;

import java.util.Arrays;

/** Pure refresh-rate selection, kept free of Android types so it can be unit tested. */
final class RefreshRate {
    private RefreshRate() {}
    private static final float[] STANDARD={23.976f,24f,25f,29.97f,30f,50f,59.94f,60f};
    /** Snap a measured or declared frame rate to a broadcast standard, or return 0 when it is not recognisable. */
    static float standard(float fps) {
        if(!(fps>0) || Float.isInfinite(fps)) return 0;
        float best=0,distance=Float.MAX_VALUE;
        for(float rate:STANDARD) { float d=Math.abs(rate-fps); if(d<distance) { distance=d; best=rate; } }
        return distance<=Math.max(0.6f,best*0.02f)?best:0;
    }
    /** Median spacing of presentation timestamps (microseconds) as frames per second; 0 when there are too few frames. */
    static float measured(long[] timestampsUs,int count) {
        if(count<8) return 0;
        long[] sorted=Arrays.copyOf(timestampsUs,count); Arrays.sort(sorted);
        long[] deltas=new long[count-1]; int n=0;
        for(int i=1;i<count;i++) { long delta=sorted[i]-sorted[i-1]; if(delta>2000 && delta<200000) deltas[n++]=delta; }
        if(n<6) return 0;
        Arrays.sort(deltas,0,n);
        long median=deltas[n/2];
        return median<=0?0:1_000_000f/median;
    }
    /**
     * Pick the display mode whose refresh rate shows the content without judder.
     * Only modes with the current resolution are considered, so the TV never changes resolution.
     * An exact rate is preferred, then an integer multiple; 25/30 fps always use 50/60 Hz. 0 means keep the current mode.
     */
    static int choose(float fps,int[] ids,int[] widths,int[] heights,float[] rates,int currentWidth,int currentHeight) {
        float content=standard(fps); if(content==0) return 0;
        int best=0; float bestScore=Float.MAX_VALUE;
        for(int i=0;i<ids.length;i++) {
            if(widths[i]!=currentWidth || heights[i]!=currentHeight) continue;
            // 25/30 Hz HDMI makes menus judder and flickers on many TVs: use 50/60 Hz; only film (23.976/24) keeps 24p.
            if(rates[i]<47 && content>24.5f) continue;
            float ratio=rates[i]/content; int multiple=Math.round(ratio);
            if(multiple<1 || multiple>3 || Math.abs(ratio-multiple)>0.003f*multiple) continue;
            // Prefer the lowest multiple (exact match); 59.94 vs 60 is decided by the ratio error.
            float score=multiple*10+Math.abs(ratio-multiple)*1000;
            if(score<bestScore) { bestScore=score; best=ids[i]; }
        }
        return best;
    }
}
