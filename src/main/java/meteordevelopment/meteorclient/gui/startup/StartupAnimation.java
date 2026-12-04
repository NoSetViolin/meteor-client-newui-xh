package meteordevelopment.meteorclient.gui.startup;

import java.util.Arrays;

/**
 * Deterministic, renderer-independent startup choreography. Coordinates use a
 * 900 x 600 minimum design space. No client systems, fonts or resource reloads
 * are needed to construct this class during Minecraft's early startup.
 */
public final class StartupAnimation {
    public static final String NAME = "xiaohansense";
    public static final int GOLD = 0xffb800, WHITE = 0xf6f8fc, BACKGROUND = 0x030e18;
    private static final float[] ADVANCE = {19.75f, 10, 21.25f, 23.5f, 22.75f, 21.25f, 22.75f, 19, 22, 22.75f, 19, 22};
    private static final float WORD_WIDTH = 246;
    // White-face outlines, in the supplied photograph's original coordinates.
    // Separate contours preserve both letters; there is no connecting stroke.
    private static final Series[] CONTOURS = {
        new Series(new float[]{208,382,360,382,422,489,488,382,635,382,501,607,
            643,872,497,872,416,727,339,872,184,872,341,607}),
        new Series(new float[]{689,382,821,382,821,556,925,556,925,382,1055,382,
            1055,872,925,872,925,685,821,685,821,872,689,872})
    };

    private StartupAnimation() {}

    public interface Canvas {
        void polygon(float[] xy, int argb);
        void image(int u, int v, int sw, int sh, float x, float y, float w, float h, int argb);
    }

    public static void draw(Canvas c, float width, float height, float time, float progress, float opacity) {
        float t = Math.max(0, time);
        float intro = out(t / .65f);
        float reveal = smooth((t - 2.65f) / .65f);
        float settle = out((t - 3.1f) / .95f);
        float stacked = smooth((t - 8.5f) / 1.5f);
        float idle = smooth((t - 4.6f) / .8f);
        float cx = width / 2, cy = height * .44f;
        float size = mix(238 * mix(.72f, 1, intro), 124, settle);
        size = mix(size, 152, stacked) * (1 + .012f * (float) Math.sin(t * 1.8) * idle);
        float groupWidth = 124 + 28 + WORD_WIDTH;
        float x = mix(cx, cx - groupWidth / 2 + 62, settle);
        x = mix(x, cx, stacked);
        float y = mix(cy, height * .40f, stacked);
        float radius = mix(size / 2, size * .24f, settle);
        rect(c, 0, 0, width, height, color(BACKGROUND, opacity));
        c.image(768, 0, 256, 256, x-size*1.9f, y-size*1.9f, size*3.8f, size*3.8f,
            color(GOLD, opacity * intro * (.18f + .035f * (float) Math.sin(t))));

        // Converging gold seeds, then the circle-to-rounded-square container.
        for (int i = 0; i < 4 && t < 1; i++) {
            float p = out((t-i*.045f)/.8f);
            float a = smooth(t/.15f) * (1-smooth((t-.4f)/.5f));
            double angle = i*Math.PI/2 + Math.PI/4;
            float d = mix(170, 48, p);
            disc(c, x+(float)Math.cos(angle)*d, y+(float)Math.sin(angle)*d, 3,
                color(GOLD, a*opacity*.7f));
        }
        rounded(c, x-size/2-1, y-size/2-1, size+2, size+2, radius+1, color(0x394044, intro*opacity));
        rounded(c, x-size/2, y-size/2, size, size, radius, color(0x111e29, intro*opacity));

        float unit = size * .79f / 905;
        float trace = smooth((t-.25f)/2.4f);
        for (Series series : CONTOURS) {
            series.draw(c, x, y, unit, trace, intro*(1-reveal)*opacity);
        }
        if (reveal > 0) {
            float w = size*.79f * mix(.96f, 1, reveal);
            c.image(0, 0, 512, 298, x-w/2, y-w*298/1024, w, w*298/512, color(WHITE, reveal*opacity));
        }
        float burst = (t-2.65f)/1.1f;
        if (burst > 0 && burst < 1) {
            for (int i = 0; i < 32; i++) {
                double angle = i*Math.PI*2/32;
                float distance = size*.48f + out(burst)*(25+(i%5)*8);
                disc(c, x+(float)Math.cos(angle)*distance, y+(float)Math.sin(angle)*distance,
                    1.1f, color(i%3 == 0 ? GOLD : WHITE, (1-burst)*opacity*.6f));
            }
        }
        float wordX = mix(cx-groupWidth/2+152, cx-WORD_WIDTH/2, stacked);
        float wordY = mix(cy-24, y+105, stacked);
        float pen = wordX;
        for (int i = 0; i < NAME.length(); i++) {
            float p = out((t-3.25f-i*.045f)/.65f);
            float lift = 17*(1-p);
            c.image(i*64, 320, 64, 64, pen-3, wordY+lift, 48, 48,
                color(i >= 7 ? GOLD : WHITE, p*opacity));
            pen += ADVANCE[i];
        }
        float underline = out((t-4.1f)/.7f);
        line(c, wordX, wordY+52, wordX+WORD_WIDTH*underline, wordY+52, 1,
            color(GOLD, underline*opacity*.4f));
        if (t > 4.6f) {
            float sweep = ((t-4.6f)%3.2f)/1.5f;
            if (sweep < 1) disc(c, wordX+WORD_WIDTH*smooth(sweep), wordY+52, 2,
                color(GOLD, (float)Math.sin(sweep*Math.PI)*opacity*.8f));
        }
        // Quiet deterministic drift during unusually long resource loads.
        for (int i = 0; i < 18 && stacked > 0; i++) {
            float px = cx + (float)Math.sin(i*2.4+t*.09)*(170+i*11);
            float py = height*.44f + (float)Math.cos(i*1.7+t*.12)*(90+i*7);
            disc(c, px, py, i%3 == 0 ? 1.5f : .8f, color(GOLD, stacked*opacity*.2f));
        }
        float left = cx-180, bottom = height-76;
        float appear = smooth((t-.15f)/.5f)*opacity;
        rounded(c, left, bottom-1.5f, 360, 3, 1.5f, color(0x25313b, appear));
        float done = clamp(progress);
        float end = left+360*done;
        float wave = smooth(done/.12f)*(1-smooth((done-.85f)/.15f))*2.8f;
        float previousX = left, previousY = bottom;
        for (float px = left+2; px <= end+2; px += 2) {
            float toX = Math.min(end, px);
            float toY = bottom+(float)Math.sin((toX-left)*Math.PI/16-t*5)*wave;
            line(c, previousX, previousY, toX, toY, 2.5f, color(GOLD, appear));
            previousX = toX;
            previousY = toY;
        }
        if (done > 0) disc(c, end, previousY, 2.2f, color(WHITE, appear));
    }

    public static int color(int rgb, float alpha) {
        return Math.round(clamp(alpha)*255) << 24 | rgb & 0xffffff;
    }

    private static void rect(Canvas c, float x, float y, float w, float h, int color) {
        c.polygon(new float[]{x,y,x+w,y,x+w,y+h,x,y+h}, color);
    }

    private static void rounded(Canvas c, float x, float y, float w, float h, float r, int color) {
        r = Math.min(r, Math.min(w,h)/2);
        float[] points = new float[4*13*2];
        for (int corner = 0; corner < 4; corner++) {
            float cx = corner == 0 || corner == 1 ? x+w-r : x+r;
            float cy = corner == 1 || corner == 2 ? y+h-r : y+r;
            for (int i = 0; i <= 12; i++) {
                double a = (corner*90-90+i*7.5)*Math.PI/180;
                int p = (corner*13+i)*2;
                points[p] = cx+(float)Math.cos(a)*r;
                points[p+1] = cy+(float)Math.sin(a)*r;
            }
        }
        c.polygon(points, color);
    }

    private static void disc(Canvas c, float x, float y, float r, int color) {
        float[] points = new float[32];
        for (int i = 0; i < 16; i++) {
            points[i*2] = x+(float)Math.cos(i*Math.PI/8)*r;
            points[i*2+1] = y+(float)Math.sin(i*Math.PI/8)*r;
        }
        c.polygon(points, color);
    }

    private static void line(Canvas c, float x1, float y1, float x2, float y2, float width, int color) {
        float length = (float)Math.hypot(x2-x1,y2-y1);
        if (length < .001f || color >>> 24 == 0) return;
        float nx = (y1-y2)/length*width/2, ny = (x2-x1)/length*width/2;
        c.polygon(new float[]{x1+nx,y1+ny,x2+nx,y2+ny,x2-nx,y2-ny,x1-nx,y1-ny}, color);
    }

    private static void circle(Canvas c, float x, float y, float r, int color) {
        float px=x+r, py=y;
        for (int i=1; i<=40; i++) {
            float nx=x+(float)Math.cos(i*Math.PI/20)*r, ny=y+(float)Math.sin(i*Math.PI/20)*r;
            line(c,px,py,nx,ny,.65f,color);
            px=nx; py=ny;
        }
    }

    private static float clamp(float x) { return Math.max(0, Math.min(1, x)); }
    private static float smooth(float x) { x=clamp(x); return x*x*(3-2*x); }
    private static float out(float x) { x=1-clamp(x); return 1-x*x*x*x; }
    private static float mix(float a, float b, float t) { return a+(b-a)*t; }

    /** Arc-length resampling and complex DFT performed once for each letter. */
    private static final class Series {
        private static final int SAMPLES=192, TERMS=64, PATH=400;
        private final float[] re=new float[TERMS], im=new float[TERMS];
        private final int[] frequency=new int[TERMS];
        private final float[] path=new float[(PATH+1)*2];

        Series(float[] polygon) {
            int n=polygon.length/2;
            float[] length=new float[n+1], zr=new float[SAMPLES], zi=new float[SAMPLES];
            for (int i=0; i<n; i++) length[i+1]=length[i]+(float)Math.hypot(
                polygon[(i+1)%n*2]-polygon[i*2], polygon[(i+1)%n*2+1]-polygon[i*2+1]);
            for (int s=0, segment=0; s<SAMPLES; s++) {
                float d=length[n]*s/SAMPLES;
                while (segment<n-1 && length[segment+1]<d) segment++;
                float u=(d-length[segment])/(length[segment+1]-length[segment]);
                zr[s]=mix(polygon[segment*2],polygon[(segment+1)%n*2],u)-612.5f;
                zi[s]=mix(polygon[segment*2+1],polygon[(segment+1)%n*2+1],u)-618.5f;
            }
            float[] cr=new float[SAMPLES], ci=new float[SAMPLES];
            Integer[] order=new Integer[SAMPLES];
            for (int k=0; k<SAMPLES; k++) {
                order[k]=k;
                for (int s=0; s<SAMPLES; s++) {
                    double angle=-2*Math.PI*k*s/SAMPLES;
                    cr[k]+=(float)(zr[s]*Math.cos(angle)-zi[s]*Math.sin(angle))/SAMPLES;
                    ci[k]+=(float)(zr[s]*Math.sin(angle)+zi[s]*Math.cos(angle))/SAMPLES;
                }
            }
            Arrays.sort(order,(a,b)->Float.compare(cr[b]*cr[b]+ci[b]*ci[b],cr[a]*cr[a]+ci[a]*ci[a]));
            for (int k=0; k<TERMS; k++) {
                int i=order[k];
                re[k]=cr[i]; im[k]=ci[i]; frequency[k]=i>SAMPLES/2 ? i-SAMPLES : i;
            }
            for (int p=0; p<=PATH; p++) for (int k=0; k<TERMS; k++) {
                double a=2*Math.PI*frequency[k]*p/PATH;
                path[p*2]+=(float)(re[k]*Math.cos(a)-im[k]*Math.sin(a));
                path[p*2+1]+=(float)(re[k]*Math.sin(a)+im[k]*Math.cos(a));
            }
        }

        void draw(Canvas c, float cx, float cy, float unit, float progress, float alpha) {
            if (alpha < .004f) return;
            float x=cx,y=cy;
            for (int k=0; k<TERMS; k++) {
                double angle=2*Math.PI*frequency[k]*progress;
                float nx=x+(float)(re[k]*Math.cos(angle)-im[k]*Math.sin(angle))*unit;
                float ny=y+(float)(re[k]*Math.sin(angle)+im[k]*Math.cos(angle))*unit;
                float radius=(float)Math.hypot(re[k],im[k])*unit;
                if (frequency[k]!=0 && radius>1.6f && k<12) {
                    circle(c,x,y,radius,color(0x8995a3,alpha*.23f));
                    line(c,x,y,nx,ny,.65f,color(GOLD,alpha*.35f));
                }
                x=nx;y=ny;
            }
            for (int p=1; p<=Math.round(progress*PATH); p++) {
                line(c,cx+path[(p-1)*2]*unit,cy+path[(p-1)*2+1]*unit,
                    cx+path[p*2]*unit,cy+path[p*2+1]*unit,1.65f,color(GOLD,alpha));
            }
            disc(c,x,y,2.5f,color(WHITE,alpha));
        }
    }
}
