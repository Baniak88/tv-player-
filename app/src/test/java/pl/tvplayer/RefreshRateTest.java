package pl.tvplayer;

import static org.junit.Assert.*;
import org.junit.Test;

public class RefreshRateTest {
    // Typical Mi Box S HDMI modes: 1080p and 2160p at 60/59.94/50/30/25/24/23.976 Hz.
    private static final float[] RATES={60f,59.94f,50f,30f,25f,24f,23.976f};
    private static int[] ids(int base) { int[] ids=new int[RATES.length]; for(int i=0;i<ids.length;i++) ids[i]=base+i; return ids; }
    private static int pick(float fps,int width,int height) {
        int n=RATES.length*2; int[] ids=new int[n],w=new int[n],h=new int[n]; float[] r=new float[n];
        for(int i=0;i<RATES.length;i++) {
            ids[i]=1+i; w[i]=1920; h[i]=1080; r[i]=RATES[i];
            ids[RATES.length+i]=101+i; w[RATES.length+i]=3840; h[RATES.length+i]=2160; r[RATES.length+i]=RATES[i];
        }
        return RefreshRate.choose(fps,ids,w,h,r,width,height);
    }
    @Test public void polishBroadcastUsesFiftyHertzWithoutChangingResolution() {
        assertEquals(3,pick(25f,1920,1080));   // 1080p50, never 25 Hz HDMI
        assertEquals(103,pick(50f,3840,2160));
    }
    @Test public void exactRatePreferredThenMultiple() {
        assertEquals(7,pick(23.976f,1920,1080));
        assertEquals(6,pick(24f,1920,1080));
        assertEquals(2,pick(29.97f,1920,1080)); // 59.94 Hz: no 29.97 Hz mode
        assertEquals(1,pick(60f,1920,1080));
    }
    @Test public void unknownRateOrResolutionKeepsCurrentMode() {
        assertEquals(0,pick(0f,1920,1080));
        assertEquals(0,pick(17f,1920,1080));
        assertEquals(0,pick(25f,1280,720));
    }
    @Test public void measuresMedianFrameSpacing() {
        long[] ts=new long[40]; for(int i=0;i<ts.length;i++) ts[i]=1_000_000L+i*40_000L;
        ts[10]=ts[9]+1; // one duplicated/odd timestamp must not change the result
        assertEquals(25f,RefreshRate.standard(RefreshRate.measured(ts,ts.length)),0.001f);
        long[] ntsc=new long[40]; for(int i=0;i<ntsc.length;i++) ntsc[i]=i*16683L;
        assertEquals(59.94f,RefreshRate.standard(RefreshRate.measured(ntsc,ntsc.length)),0.001f);
        assertEquals(0f,RefreshRate.measured(ts,4),0f);
    }
}
