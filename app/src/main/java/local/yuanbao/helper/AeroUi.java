package local.yuanbao.helper;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.view.animation.DecelerateInterpolator;

/** Custom Frutiger Aero frosted-glass & retro-mechanical UI components. */
final class AeroUi {

    static float dp(Context c,float v){return v*c.getResources().getDisplayMetrics().density;}
    static int dpi(Context c,float v){return Math.round(dp(c,v));}

    static Typeface loadFont(Context c,String assetPath,Typeface fallback){
        return loadFont(c,assetPath,500,fallback);
    }
    static Typeface loadFont(Context c,String assetPath,int weight,Typeface fallback){
        try{
            return new Typeface.Builder(c.getAssets(),assetPath)
                .setFontVariationSettings("'wght' "+weight)
                .build();
        }catch(Exception e){
            try{return Typeface.createFromAsset(c.getAssets(),assetPath);}
            catch(Exception ignored){return fallback;}
        }
    }

    /** Full-screen deep daytime Frutiger Aero aqua-glass wave & bubble backdrop. */
    static final class BackdropDrawable extends Drawable {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override public void draw(Canvas canvas){
            Rect b=getBounds();
            float w=b.width(),h=b.height();
            if(w<=0||h<=0)return;

            // Base luminous deep-daytime aqua gradient
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0,0,w*0.25f,h,
                new int[]{0xFFD8ECEF,0xFFBDE0E7,0xFF83C4D5,0xFF5DA6BE},
                new float[]{0f,0.34f,0.68f,1f},Shader.TileMode.CLAMP));
            canvas.drawRect(b,p);

            // Soft upper-left daylight glow
            p.setShader(new RadialGradient(w*0.18f,h*0.12f,w*0.85f,
                new int[]{0x70FFFFFF,0x22E8F8FA,0x00FFFFFF},
                new float[]{0f,0.5f,1f},Shader.TileMode.CLAMP));
            canvas.drawRect(b,p);

            // Sweeping Aero aqua ribbon 1 (middle-left to right)
            Path wave1=new Path();
            wave1.moveTo(-w*0.05f,h*0.44f);
            wave1.cubicTo(w*0.28f,h*0.36f,w*0.64f,h*0.58f,w*1.05f,h*0.38f);
            wave1.lineTo(w*1.05f,h*0.62f);
            wave1.cubicTo(w*0.68f,h*0.74f,w*0.30f,h*0.52f,-w*0.05f,h*0.65f);
            wave1.close();
            p.setShader(new LinearGradient(0,h*0.36f,w,h*0.70f,
                new int[]{0x6026B5A8,0x781A8FB0,0x552979A8},null,Shader.TileMode.CLAMP));
            canvas.drawPath(wave1,p);

            // Sweeping Aero cyan-emerald ribbon 2
            Path wave2=new Path();
            wave2.moveTo(-w*0.05f,h*0.56f);
            wave2.cubicTo(w*0.32f,h*0.46f,w*0.62f,h*0.66f,w*1.05f,h*0.52f);
            wave2.lineTo(w*1.05f,h*0.72f);
            wave2.cubicTo(w*0.60f,h*0.80f,w*0.26f,h*0.62f,-w*0.05f,h*0.74f);
            wave2.close();
            p.setShader(new LinearGradient(0,h*0.46f,w,h*0.76f,
                new int[]{0x5536C7B2,0x50188EA8,0x30FFFFFF},null,Shader.TileMode.CLAMP));
            canvas.drawPath(wave2,p);

            // Crisp glossy highlight line along wave crest
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w*0.004f);
            p.setColor(0x66FFFFFF);
            Path crest=new Path();
            crest.moveTo(-w*0.05f,h*0.44f);
            crest.cubicTo(w*0.28f,h*0.36f,w*0.64f,h*0.58f,w*1.05f,h*0.38f);
            canvas.drawPath(crest,p);

            // Translucent Frutiger Aero glass bubbles
            drawBubble(canvas,w*0.95f,h*0.36f,w*0.14f);
            drawBubble(canvas,w*0.04f,h*0.44f,w*0.075f);
            drawBubble(canvas,w*0.96f,h*0.59f,w*0.06f);
            drawBubble(canvas,w*0.12f,h*0.79f,w*0.05f);
            drawBubble(canvas,w*0.85f,h*0.85f,w*0.09f);
        }

        private void drawBubble(Canvas c,float cx,float cy,float r){
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            p.setShader(new RadialGradient(cx-r*0.28f,cy-r*0.28f,r*1.15f,
                new int[]{0x66FFFFFF,0x22C8F2F8,0x3858AFC4},
                new float[]{0f,0.62f,1f},Shader.TileMode.CLAMP));
            c.drawCircle(cx,cy,r,p);

            // Outer translucent rim
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f,r*0.03f));
            p.setColor(0x66FFFFFF);
            c.drawCircle(cx,cy,r,p);

            // Top-left specular highlight oval
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x88FFFFFF);
            c.save();
            c.rotate(-32f,cx-r*0.35f,cy-r*0.35f);
            c.drawOval(cx-r*0.52f,cy-r*0.46f,cx-r*0.16f,cy-r*0.24f,p);
            c.restore();
        }
        @Override public void setAlpha(int alpha){}
        @Override public void setColorFilter(ColorFilter cf){}
        @Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }

    /** Translucent frosted iOS-Aero glass card with inner white bevel and chrome edge. */
    static final class GlassDrawable extends Drawable {
        private final float radius;
        private final boolean recessed;
        private boolean dimmed,dense;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf=new RectF();
        private final RectF gloss=new RectF();

        GlassDrawable(float radiusPx,boolean recessed){this.radius=radiusPx;this.recessed=recessed;}
        GlassDrawable setDense(boolean d){dense=d;invalidateSelf();return this;}
        void setDimmed(boolean d){if(dimmed!=d){dimmed=d;invalidateSelf();}}

        @Override public void draw(Canvas c){
            Rect b=getBounds();
            if(b.width()<=0||b.height()<=0)return;
            float r=Math.min(radius,Math.min(b.width(),b.height())*0.5f);
            rf.set(b.left+1.5f,b.top+1.5f,b.right-1.5f,b.bottom-3.5f);

            // Layered soft drop shadow for floating Aero glass depth
            if(!recessed){
                p.setStyle(Paint.Style.FILL);
                p.setShader(null);
                p.setColor(dense?0x2606242E:0x1C082C36);
                c.drawRoundRect(new RectF(rf.left-0.5f,rf.top+4.5f,rf.right+0.5f,rf.bottom+6f),r,r,p);
                p.setColor(dense?0x3806242E:0x2E082C36);
                c.drawRoundRect(new RectF(rf.left,rf.top+2.5f,rf.right,rf.bottom+3.8f),r,r,p);
            }

            // Frosted glass body gradient
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            if(recessed){
                p.setShader(new LinearGradient(0,rf.top,0,rf.bottom,
                    new int[]{0x558BB1BD,0x40C6E1EA,0x66EEF8FA},null,Shader.TileMode.CLAMP));
            }else if(dense){
                p.setShader(new LinearGradient(0,rf.top,0,rf.bottom,
                    new int[]{0xF0F2FAFC,0xE8DCF0F5,0xE2C8E4ED},
                    new float[]{0f,0.52f,1f},Shader.TileMode.CLAMP));
            }else if(dimmed){
                p.setShader(new LinearGradient(0,rf.top,0,rf.bottom,
                    new int[]{0x75E4F2F5,0x55BCD7E0},null,Shader.TileMode.CLAMP));
            }else{
                p.setShader(new LinearGradient(0,rf.top,0,rf.bottom,
                    new int[]{0xCCF2FAFC,0xA8DCF0F5,0x94C6E3EC},
                    new float[]{0f,0.52f,1f},Shader.TileMode.CLAMP));
            }
            c.drawRoundRect(rf,r,r,p);

            // Top glass specular sheen
            if(!recessed&&!dimmed){
                c.save();
                Path clip=new Path();
                clip.addRoundRect(rf,r,r,Path.Direction.CW);
                c.clipPath(clip);
                gloss.set(rf.left,rf.top,rf.right,rf.top+rf.height()*0.42f);
                p.setShader(new LinearGradient(0,gloss.top,0,gloss.bottom,
                    new int[]{0x58FFFFFF,0x08FFFFFF},null,Shader.TileMode.CLAMP));
                c.drawRect(gloss,p);
                c.restore();
            }

            // Inner white specular rim
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f);
            p.setColor(recessed?0x88FFFFFF:0xCCFFFFFF);
            RectF inner=new RectF(rf.left+1.4f,rf.top+1.4f,rf.right-1.4f,rf.bottom-1.4f);
            c.drawRoundRect(inner,Math.max(1f,r-1.5f),Math.max(1f,r-1.5f),p);

            // Outer cool silver-aqua edge
            p.setStrokeWidth(1.5f);
            p.setColor(recessed?0x664A727E:0x705B8694);
            c.drawRoundRect(rf,r,r,p);
        }
        @Override public void setAlpha(int alpha){}
        @Override public void setColorFilter(ColorFilter cf){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }

    /** Glossy retro-mechanical gel or brushed-silver button with chrome double bevel. */
    static final class GelButton extends View {
        static final int STYLE_EMERALD=0,STYLE_SILVER=1,STYLE_STOP=2,STYLE_DIM_CONFIRM=3;
        private String label;
        private int style;
        private float textSp=16f;
        private boolean pressedDown;
        private Typeface tf;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF outer=new RectF(),inner=new RectF(),gloss=new RectF();

        GelButton(Context c,String text,int style,Typeface tf){
            super(c);this.label=text;this.style=style;this.tf=tf;
            setClickable(true);
        }
        GelButton setTextSp(float sp){this.textSp=sp;invalidate();return this;}
        void setLabelAndStyle(String text,int newStyle){
            if(!text.equals(label)||style!=newStyle){label=text;style=newStyle;invalidate();}
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(!isEnabled())return false;
            if(e.getAction()==MotionEvent.ACTION_DOWN){pressedDown=true;animate().scaleX(0.97f).scaleY(0.97f).setDuration(70).start();invalidate();}
            else if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL){
                pressedDown=false;animate().scaleX(1f).scaleY(1f).setDuration(110).start();invalidate();
            }
            return super.onTouchEvent(e);
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float r=dp(getContext(),13f);
            outer.set(dp(getContext(),1.5f),dp(getContext(),1.5f),w-dp(getContext(),1.5f),h-dp(getContext(),2.5f));

            // Layered drop shadow
            p.setStyle(Paint.Style.FILL);p.setShader(null);
            p.setColor(pressedDown?0x22042028:0x48042028);
            c.drawRoundRect(new RectF(outer.left,outer.top+dp(getContext(),2.2f),outer.right,outer.bottom+dp(getContext(),3.2f)),r,r,p);

            // Outer chrome/titanium bevel ring
            p.setAlpha(255);
            p.setShader(new LinearGradient(0,outer.top,0,outer.bottom,
                new int[]{0xFFF0F6F8,0xFF9FB4BC,0xFF566D75,0xFFD8E6EB},
                new float[]{0f,0.45f,0.82f,1f},Shader.TileMode.CLAMP));
            c.drawRoundRect(outer,r,r,p);

            float pad=dp(getContext(),2.6f);
            inner.set(outer.left+pad,outer.top+pad,outer.right-pad,outer.bottom-pad);
            float ir=Math.max(4f,r-pad*0.7f);

            // Inner gel / brushed metal fill
            if(style==STYLE_EMERALD){
                p.setShader(new LinearGradient(0,inner.top,0,inner.bottom,
                    pressedDown?new int[]{0xFF07544D,0xFF043E3B,0xFF0A665E}:new int[]{0xFF147D72,0xFF054B48,0xFF0B6861},
                    new float[]{0f,0.52f,1f},Shader.TileMode.CLAMP));
            }else if(style==STYLE_STOP){
                p.setShader(new LinearGradient(0,inner.top,0,inner.bottom,
                    pressedDown?new int[]{0xFF8C2A20,0xFF6B1E17,0xFF5E1913}:new int[]{0xFFB83E30,0xFF7B211A,0xFF9C2E24},
                    new float[]{0f,0.52f,1f},Shader.TileMode.CLAMP));
            }else if(style==STYLE_DIM_CONFIRM){
                p.setShader(new LinearGradient(0,inner.top,0,inner.bottom,
                    pressedDown?new int[]{0xFF663834,0xFF4D2926,0xFF5C312D}:new int[]{0xFF87524C,0xFF5F3530,0xFF75423C},
                    new float[]{0f,0.52f,1f},Shader.TileMode.CLAMP));
            }else{
                p.setShader(new LinearGradient(0,inner.top,0,inner.bottom,
                    pressedDown?new int[]{0xFFCFDCE1,0xFFB1C2C9,0xFF96AAB2}:new int[]{0xFFF1F7F9,0xFFC8D6DC,0xFFA6B9C1},
                    new float[]{0f,0.54f,1f},Shader.TileMode.CLAMP));
            }
            c.drawRoundRect(inner,ir,ir,p);

            // Glossy top-half Aero reflection
            c.save();
            Path clip=new Path();clip.addRoundRect(inner,ir,ir,Path.Direction.CW);c.clipPath(clip);
            gloss.set(inner.left,inner.top,inner.right,inner.top+inner.height()*0.48f);
            p.setShader(new LinearGradient(0,gloss.top,0,gloss.bottom,
                style==STYLE_SILVER?new int[]{0x80FFFFFF,0x14FFFFFF}:new int[]{0x48FFFFFF,0x0AFFFFFF},
                null,Shader.TileMode.CLAMP));
            c.drawRect(gloss,p);

            // Subtle bottom inner aqua bounce light on emerald
            if(style==STYLE_EMERALD){
                p.setShader(new LinearGradient(0,inner.bottom-inner.height()*0.25f,0,inner.bottom,
                    new int[]{0x0029D1A8,0x4838E5C0},null,Shader.TileMode.CLAMP));
                c.drawRect(inner.left,inner.bottom-inner.height()*0.25f,inner.right,inner.bottom,p);
            }
            c.restore();

            // Inner crisp border
            p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.2f);
            p.setColor(style==STYLE_SILVER?0xAAFFFFFF:0x44FFFFFF);
            c.drawRoundRect(inner,ir,ir,p);

            // Centered label with subtle embossed shadow & auto-fit to width
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(tf);
            p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.CENTER);
            float sz=dp(getContext(),textSp);
            float maxW=inner.width()-dp(getContext(),12f);
            p.setTextSize(sz);
            while(sz>dp(getContext(),10.5f)&&p.measureText(label)>maxW){sz-=dp(getContext(),0.8f);p.setTextSize(sz);}
            Paint.FontMetrics fm=p.getFontMetrics();
            float ty=inner.centerY()-(fm.ascent+fm.descent)*0.5f;
            p.setColor(style==STYLE_SILVER?0x99FFFFFF:0x77001A18);
            c.drawText(label,inner.centerX(),ty+(style==STYLE_SILVER?1.5f:-1.2f),p);
            p.setColor(style==STYLE_SILVER?0xFF18333A:0xFFFFFFFF);
            c.drawText(label,inner.centerX(),ty,p);
            p.setFakeBoldText(false);
        }
    }

    /** Top-right frosted chrome pill with glowing jewel LED status indicator. */
    static final class LedStatusPill extends View {
        private boolean healthy,running;
        private Typeface tf;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf=new RectF();

        LedStatusPill(Context c,Typeface tf){super(c);this.tf=tf;setClickable(true);}
        void setStatus(boolean ok,boolean run){
            if(healthy!=ok||running!=run){healthy=ok;running=run;invalidate();}
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float r=h*0.5f;
            rf.set(dp(getContext(),1f),dp(getContext(),1f),w-dp(getContext(),1f),h-dp(getContext(),1.5f));

            // Chrome outer ring
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            p.setShader(new LinearGradient(0,rf.top,0,rf.bottom,
                new int[]{0xFFEEF6F8,0xFF9EB4BD,0xFF6B8590,0xFFE2EFF3},null,Shader.TileMode.CLAMP));
            c.drawRoundRect(rf,r,r,p);

            float pad=dp(getContext(),2.2f);
            RectF inner=new RectF(rf.left+pad,rf.top+pad,rf.right-pad,rf.bottom-pad);
            p.setShader(new LinearGradient(0,inner.top,0,inner.bottom,
                (!running&&!healthy)
                    ?new int[]{0xF2FDF0EE,0xD8F2CECA,0xE4E2B6B2}
                    :new int[]{0xE8F4FAFC,0xC4CDE2E8,0xD8B5CFD8},
                null,Shader.TileMode.CLAMP));
            c.drawRoundRect(inner,inner.height()*0.5f,inner.height()*0.5f,p);

            // Jewel LED dot (cyan=running, emerald=healthy, ruby-red=alert)
            float ledR=dp(getContext(),5.5f);
            float ledX=inner.left+dp(getContext(),13f);
            float ledY=inner.centerY();
            int cCore=running?0xFF56F0FF:(healthy?0xFF6CF2AE:0xFFFF887A);
            int cMid=running?0xFF0A98B8:(healthy?0xFF10985C:0xFFD92B24);
            int cRim=running?0xFF044A5E:(healthy?0xFF085432:0xFF7A0D0A);
            // Soft outer halo
            p.setAlpha(255);
            p.setShader(new RadialGradient(ledX,ledY,ledR*2.0f,
                new int[]{running?0x5522C8E8:(healthy?0x5522D68A:0x66EE332A),0x00000000},null,Shader.TileMode.CLAMP));
            c.drawCircle(ledX,ledY,ledR*2.0f,p);
            // Jewel sphere
            p.setShader(new RadialGradient(ledX-ledR*0.3f,ledY-ledR*0.3f,ledR*1.2f,
                new int[]{cCore,cMid,cRim},new float[]{0f,0.55f,1f},Shader.TileMode.CLAMP));
            c.drawCircle(ledX,ledY,ledR,p);
            // Tiny white specular pinpoint
            p.setShader(null);p.setColor(0xDDFFFFFF);
            c.drawCircle(ledX-ledR*0.32f,ledY-ledR*0.32f,ledR*0.26f,p);

            // Label
            String text=running?"运行中":(healthy?"就绪":"异常");
            p.setTypeface(tf);p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(dp(getContext(),13.5f));
            p.setColor((!running&&!healthy)?0xFF8B1814:0xFF17363E);
            Paint.FontMetrics fm=p.getFontMetrics();
            float ty=inner.centerY()-(fm.ascent+fm.descent)*0.5f;
            c.drawText(text,ledX+ledR+dp(getContext(),7f),ty,p);
            p.setFakeBoldText(false);
        }
    }

    /** Circular mechanical Frutiger Aero progress gauge (left side of Hero Console). */
    static final class AeroGaugeView extends View {
        private int done=0,total=5;
        private String subtitle="今日进度";
        private float animFraction=0f;
        private Typeface cnTf,numTf;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcRect=new RectF();

        AeroGaugeView(Context c,Typeface cnTf,Typeface numTf){super(c);this.cnTf=cnTf;this.numTf=numTf;}

        void setProgress(int done,int total,String sub){
            this.done=done;this.total=Math.max(1,total);this.subtitle=sub;
            float target=Math.min(1f,Math.max(0f,(float)done/this.total));
            if(Math.abs(target-animFraction)>0.01f){
                ValueAnimator va=ValueAnimator.ofFloat(animFraction,target);
                va.setDuration(420);va.setInterpolator(new DecelerateInterpolator());
                va.addUpdateListener(a->{animFraction=(Float)a.getAnimatedValue();invalidate();});
                va.start();
            }else{animFraction=target;invalidate();}
        }

        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float size=Math.min(w,h)-dp(getContext(),6f);
            float cx=w*0.5f,cy=h*0.52f,r=size*0.5f;

            // Outer recessed metallic glass bezel
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            p.setShader(new LinearGradient(cx,cy-r,cx,cy+r,
                new int[]{0xAAB8CDD4,0xDDECF7FA,0x9988A6B2},null,Shader.TileMode.CLAMP));
            c.drawCircle(cx,cy,r,p);

            // Inner glass dial face
            float innerR=r-dp(getContext(),3f);
            p.setShader(new RadialGradient(cx,cy-innerR*0.25f,innerR*1.2f,
                new int[]{0xF2F7FCFD,0xD8D7ECF1,0xC0B2D2DC},
                new float[]{0f,0.65f,1f},Shader.TileMode.CLAMP));
            c.drawCircle(cx,cy,innerR,p);

            // Crisp white rim
            p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.6f);
            p.setColor(0xCCFFFFFF);
            c.drawCircle(cx,cy,innerR,p);

            // Recessed track arc (240 deg sweep from 150 to 390)
            float trackStroke=dp(getContext(),9.5f);
            float trackR=innerR-dp(getContext(),9.5f);
            arcRect.set(cx-trackR,cy-trackR,cx+trackR,cy+trackR);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(trackStroke);
            p.setColor(0x2A0E4650);
            c.drawArc(arcRect,145f,250f,false,p);

            // Luminous emerald-aqua progress arc
            if(animFraction>0.005f){
                float sweep=250f*animFraction;
                p.setAlpha(255);
                p.setShader(new SweepGradient(cx,cy,
                    new int[]{0xFF109878,0xFF2CE0B2,0xFF7AF2D4,0xFF0C7E6A,0xFF109878},null));
                c.drawArc(arcRect,145f,sweep,false,p);
                // Glossy inner sheen stroke
                p.setShader(null);
                p.setStrokeWidth(trackStroke*0.32f);
                p.setColor(0x66FFFFFF);
                c.drawArc(arcRect,145f,sweep,false,p);
            }

            // Fine mechanical tick marks inside the ring
            float tickOuter=trackR-trackStroke*0.68f;
            p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.BUTT);
            int ticks=30;
            for(int i=0;i<=ticks;i++){
                double ang=Math.toRadians(145.0+250.0*i/ticks);
                boolean major=(i%5==0);
                float len=dp(getContext(),major?5.2f:2.8f);
                p.setStrokeWidth(dp(getContext(),major?1.3f:0.85f));
                p.setColor(major?0x88355E68:0x554E7680);
                float x1=cx+(float)Math.cos(ang)*tickOuter;
                float y1=cy+(float)Math.sin(ang)*tickOuter;
                float x2=cx+(float)Math.cos(ang)*(tickOuter-len);
                float y2=cy+(float)Math.sin(ang)*(tickOuter-len);
                c.drawLine(x1,y1,x2,y2,p);
            }

            // Center numbers: "5/5"
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(numTf);
            p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(dp(getContext(),27f));
            p.setColor(0xFF102E36);
            c.drawText(done+"/"+total,cx,cy+dp(getContext(),4f),p);

            // Subtitle: "今日进度"
            p.setTypeface(cnTf);
            p.setFakeBoldText(false);
            p.setTextSize(dp(getContext(),11f));
            p.setColor(0xFF3E646E);
            c.drawText(subtitle,cx,cy+dp(getContext(),21f),p);
        }
    }

    /** Glossy 3D emerald gel checkbox square (or recessed glass square when unchecked). */
    static final class CheckBadge extends View {
        private boolean checked=true;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf=new RectF();

        CheckBadge(Context c){super(c);}
        void setChecked(boolean ch){if(checked!=ch){checked=ch;invalidate();}}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float r=dp(getContext(),7f);
            rf.set(1.5f,1.5f,w-1.5f,h-1.5f);
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            if(checked){
                p.setShader(new LinearGradient(0,rf.top,0,rf.bottom,
                    new int[]{0xFF3BD898,0xFF149E66,0xFF0A734B},null,Shader.TileMode.CLAMP));
                c.drawRoundRect(rf,r,r,p);
                // Top gloss sheen
                c.save();
                Path clip=new Path();clip.addRoundRect(rf,r,r,Path.Direction.CW);c.clipPath(clip);
                p.setShader(new LinearGradient(0,rf.top,0,rf.centerY(),
                    new int[]{0x66FFFFFF,0x08FFFFFF},null,Shader.TileMode.CLAMP));
                c.drawRect(rf.left,rf.top,rf.right,rf.centerY(),p);
                c.restore();
                // Border
                p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);
                p.setColor(0x990A593B);
                c.drawRoundRect(rf,r,r,p);
                // White checkmark
                p.setStrokeWidth(dp(getContext(),2.4f));
                p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
                p.setColor(0xFFFFFFFF);
                Path tick=new Path();
                tick.moveTo(w*0.26f,h*0.52f);
                tick.lineTo(w*0.44f,h*0.70f);
                tick.lineTo(w*0.76f,h*0.33f);
                c.drawPath(tick,p);
            }else{
                p.setShader(new LinearGradient(0,rf.top,0,rf.bottom,
                    new int[]{0x668AAAB6,0x44D8ECF2},null,Shader.TileMode.CLAMP));
                c.drawRoundRect(rf,r,r,p);
                p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);
                p.setColor(0x88628490);
                c.drawRoundRect(rf,r,r,p);
            }
        }
    }

    /** Slim luminous aqua-glass progress bar for each Bento skill tile. */
    static final class SkillProgressBar extends View {
        private float progress=0f;
        private boolean enabledSkill=true;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf=new RectF(),fill=new RectF();

        SkillProgressBar(Context c){super(c);}
        void setProgress(float fraction,boolean enabled){
            progress=Math.min(1f,Math.max(0f,fraction));enabledSkill=enabled;invalidate();
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float r=h*0.5f;
            rf.set(0.5f,0.5f,w-0.5f,h-0.5f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0,0,0,h,new int[]{0x382A5560,0x18FFFFFF},null,Shader.TileMode.CLAMP));
            c.drawRoundRect(rf,r,r,p);
            if(progress>0.01f&&enabledSkill){
                float fw=Math.max(h,w*progress);
                fill.set(0.5f,0.5f,fw-0.5f,h-0.5f);
                p.setAlpha(255);
                p.setShader(new LinearGradient(0,0,fw,0,
                    new int[]{0xFF0E8F78,0xFF28D6AA,0xFF6EF0CA},null,Shader.TileMode.CLAMP));
                c.drawRoundRect(fill,r,r,p);
                p.setShader(null);p.setColor(0x55FFFFFF);
                c.drawRoundRect(new RectF(fill.left+1f,fill.top+0.5f,fill.right-1f,fill.centerY()),r,r,p);
            }
            p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1f);
            p.setColor(0x55FFFFFF);
            c.drawRoundRect(rf,r,r,p);
        }
    }

    /** Retro-mechanical CD-brushed silver thumb toggle switch inside a recessed emerald trough. */
    static final class MechanicalSwitch extends View {
        interface OnToggle { void onChanged(boolean on); }
        private boolean checked;
        private boolean locked;
        private float pos;
        private OnToggle listener;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF track=new RectF();

        MechanicalSwitch(Context c,boolean initial){
            super(c);checked=initial;pos=initial?1f:0f;setClickable(true);
            setOnClickListener(v->toggle());
        }
        void setOnToggle(OnToggle l){listener=l;}
        void setLocked(boolean l){
            if(locked!=l){locked=l;setAlpha(l?0.48f:1f);setClickable(!l);invalidate();}
        }
        void setChecked(boolean on){
            if(checked==on)return;
            checked=on;
            animateTo(on?1f:0f);
        }
        private void toggle(){
            if(locked)return;
            checked=!checked;
            animateTo(checked?1f:0f);
            if(listener!=null)listener.onChanged(checked);
        }
        private void animateTo(float target){
            ValueAnimator va=ValueAnimator.ofFloat(pos,target);
            va.setDuration(200);va.setInterpolator(new DecelerateInterpolator());
            va.addUpdateListener(a->{pos=(Float)a.getAnimatedValue();invalidate();});
            va.start();
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float r=h*0.5f;
            track.set(1.5f,1.5f,w-1.5f,h-1.5f);

            // Recessed metallic bezel
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            p.setShader(new LinearGradient(0,track.top,0,track.bottom,
                new int[]{0xAA3A5860,0xCCFFFFFF},null,Shader.TileMode.CLAMP));
            c.drawRoundRect(track,r,r,p);

            float pad=dp(getContext(),2f);
            RectF trough=new RectF(track.left+pad,track.top+pad,track.right-pad,track.bottom-pad);
            float tr=trough.height()*0.5f;

            // Trough fill (deep glowing emerald when ON, cool recessed slate when OFF)
            int topC=blend(0xFF5D7680,0xFF044940,pos);
            int botC=blend(0xFF8CA3AD,0xFF14B48C,pos);
            p.setShader(new LinearGradient(0,trough.top,0,trough.bottom,new int[]{topC,botC},null,Shader.TileMode.CLAMP));
            c.drawRoundRect(trough,tr,tr,p);

            // Inner top shadow for recessed depth
            p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2f);
            p.setColor(0x44001A16);
            c.drawRoundRect(trough,tr,tr,p);

            // CD-brushed circular metallic thumb
            float thumbR=trough.height()*0.46f;
            float minX=trough.left+thumbR+dp(getContext(),1.5f);
            float maxX=trough.right-thumbR-dp(getContext(),1.5f);
            float tx=minX+(maxX-minX)*pos;
            float ty=trough.centerY();

            // Thumb shadow
            p.setStyle(Paint.Style.FILL);p.setColor(0x55001E1A);
            c.drawCircle(tx,ty+dp(getContext(),1.5f),thumbR,p);

            // CD conical brushed silver gradient
            p.setAlpha(255);
            p.setShader(new SweepGradient(tx,ty,
                new int[]{0xFFF4F9FA,0xFFB4C4CC,0xFFF0F6F8,0xFF8EA2AC,0xFFEEF5F7,0xFFAEC0C8,0xFFF4F9FA},null));
            c.drawCircle(tx,ty,thumbR,p);

            // Crisp metallic rim
            p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);
            p.setColor(0xCCFFFFFF);
            c.drawCircle(tx,ty,thumbR-0.5f,p);
            p.setStrokeWidth(1f);p.setColor(0x66466068);
            c.drawCircle(tx,ty,thumbR,p);
        }
        private static int blend(int a,int b,float t){
            int r=Math.round(((a>>16)&255)*(1-t)+((b>>16)&255)*t);
            int g=Math.round(((a>>8)&255)*(1-t)+((b>>8)&255)*t);
            int bl=Math.round((a&255)*(1-t)+(b&255)*t);
            return Color.rgb(r,g,bl);
        }
    }

    /** Etched metallic mini icons for the bottom floating dock (0=accessibility, 1=battery, 2=log). */
    static final class DockIcon extends View {
        private final int type;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        DockIcon(Context c,int type){super(c);this.type=type;}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            p.setColor(0xFF284B54);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            if(type==0){
                // Accessibility figure
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(w*0.5f,h*0.24f,w*0.12f,p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(getContext(),1.9f));
                c.drawLine(w*0.22f,h*0.43f,w*0.78f,h*0.43f,p);
                c.drawLine(w*0.5f,h*0.43f,w*0.5f,h*0.64f,p);
                c.drawLine(w*0.5f,h*0.64f,w*0.34f,h*0.86f,p);
                c.drawLine(w*0.5f,h*0.64f,w*0.66f,h*0.86f,p);
            }else if(type==1){
                // Battery with bolt
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(getContext(),1.7f));
                c.drawRoundRect(new RectF(w*0.26f,h*0.22f,w*0.74f,h*0.86f),dp(getContext(),2.5f),dp(getContext(),2.5f),p);
                p.setStyle(Paint.Style.FILL);
                c.drawRect(w*0.40f,h*0.13f,w*0.60f,h*0.22f,p);
                Path bolt=new Path();
                bolt.moveTo(w*0.54f,h*0.33f);bolt.lineTo(w*0.39f,h*0.56f);bolt.lineTo(w*0.50f,h*0.56f);
                bolt.lineTo(w*0.45f,h*0.75f);bolt.lineTo(w*0.62f,h*0.50f);bolt.lineTo(w*0.51f,h*0.50f);bolt.close();
                c.drawPath(bolt,p);
            }else{
                // Log document lines
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(getContext(),1.7f));
                c.drawRoundRect(new RectF(w*0.22f,h*0.16f,w*0.78f,h*0.84f),dp(getContext(),3f),dp(getContext(),3f),p);
                c.drawLine(w*0.34f,h*0.36f,w*0.66f,h*0.36f,p);
                c.drawLine(w*0.34f,h*0.52f,w*0.66f,h*0.52f,p);
                c.drawLine(w*0.34f,h*0.68f,w*0.56f,h*0.68f,p);
            }
        }
    }

    /** Subtle downward chevron indicator below each Bento tile's progress bar. */
    static final class ChevronView extends View {
        private final boolean active;
        private int count;
        private Typeface tf;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);

        ChevronView(Context c,boolean active,Typeface tf){
            super(c);this.active=active;this.tf=tf;
            setClickable(active);
        }
        void setCount(int n){if(count!=n){count=n;invalidate();}}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float cx=w*0.5f,cy=h*0.54f;
            float dx=dp(getContext(),4.5f),dy=dp(getContext(),2.6f);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(dp(getContext(),active?1.9f:1.45f));
            p.setColor(active?0xFF10585E:0x423E5E68);

            if(active&&count>0){
                String label="忽略 "+count;
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(tf);
                p.setTextSize(dp(getContext(),9.8f));
                p.setTextAlign(Paint.Align.CENTER);
                float tw=p.measureText(label);
                float startX=cx-(tw+dp(getContext(),12f))*0.5f;
                Paint.FontMetrics fm=p.getFontMetrics();
                float ty=cy-(fm.ascent+fm.descent)*0.5f;
                p.setColor(0xFF10585E);
                c.drawText(label,startX+tw*0.5f,ty,p);
                float ax=startX+tw+dp(getContext(),7f);
                p.setStyle(Paint.Style.STROKE);
                Path ch=new Path();
                ch.moveTo(ax-dx*0.8f,cy-dy*0.75f);
                ch.lineTo(ax,cy+dy*0.85f);
                ch.lineTo(ax+dx*0.8f,cy-dy*0.75f);
                c.drawPath(ch,p);
                return;
            }

            Path ch=new Path();
            ch.moveTo(cx-dx,cy-dy);
            ch.lineTo(cx,cy+dy);
            ch.lineTo(cx+dx,cy-dy);
            c.drawPath(ch,p);
        }
    }

    /** Six compact jewel status dots shown on the Hero card in the floating deck. */
    static final class SkillDotsView extends View {
        // state: 0=dim/disabled, 1=pending, 2=done
        private final int[] states=new int[Rules.IDS.length];
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);

        SkillDotsView(Context c){super(c);}
        void setStates(int[] next){
            boolean changed=false;
            for(int i=0;i<states.length&&i<next.length;i++){
                if(states[i]!=next[i]){states[i]=next[i];changed=true;}
            }
            if(changed)invalidate();
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float r=dp(getContext(),4.2f);
            float maxGap=states.length>1?(w-(r*2f*states.length)-dp(getContext(),3f))/(states.length-1):0f;
            float gap=Math.max(dp(getContext(),3f),Math.min(dp(getContext(),8.5f),maxGap));
            float cy=h*0.5f;
            float x=r+dp(getContext(),1.5f);
            for(int st:states){
                p.setStyle(Paint.Style.FILL);
                p.setAlpha(255);
                if(st==2){
                    p.setShader(new RadialGradient(x-r*0.3f,cy-r*0.3f,r*1.3f,
                        new int[]{0xFF7CF8C0,0xFF10A86C,0xFF076240},null,Shader.TileMode.CLAMP));
                }else if(st==1){
                    p.setShader(new RadialGradient(x-r*0.3f,cy-r*0.3f,r*1.3f,
                        new int[]{0xFFDDF5FA,0xFF7AB8C8,0xFF4B8494},null,Shader.TileMode.CLAMP));
                }else{
                    p.setShader(null);
                    p.setColor(0x454A6B74);
                }
                c.drawCircle(x,cy,r,p);
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f);
                p.setColor(st==0?0x33FFFFFF:0xAAFFFFFF);
                c.drawCircle(x,cy,r,p);
                x+=r*2f+gap;
            }
        }
    }

    /** Frosted glass pill grabber at the top of an expanded Scheme-A sheet. */
    static final class AeroGrabberView extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf=new RectF();
        AeroGrabberView(Context c){super(c);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float barW=dp(getContext(),42f);
            float barH=dp(getContext(),4.5f);
            rf.set((w-barW)*0.5f,(h-barH)*0.5f,(w+barW)*0.5f,(h+barH)*0.5f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x78365C66);
            c.drawRoundRect(rf,barH*0.5f,barH*0.5f,p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1f);
            p.setColor(0x99FFFFFF);
            c.drawRoundRect(rf,barH*0.5f,barH*0.5f,p);
        }
    }

    /** Circular Aero-rimmed avatar view loading a locally cropped PNG or fallback monogram. */
    static final class AvatarView extends View {
        private Bitmap bmp;
        private String fallback="元";
        private boolean isQq;
        private Typeface tf;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final Path clipPath=new Path();
        private final RectF dst=new RectF();

        AvatarView(Context c,Typeface tf){super(c);this.tf=tf;}
        void bind(String path,String nick,boolean isQq){
            this.isQq=isQq;
            this.fallback=(nick!=null&&!nick.isEmpty())?nick.substring(0,1):(isQq?"Q":"微");
            Bitmap loaded=null;
            if(path!=null&&!path.isEmpty()){
                try{
                    java.io.File f=new java.io.File(path);
                    if(f.exists())loaded=BitmapFactory.decodeFile(path);
                }catch(Exception ignored){}
            }
            bmp=loaded;
            invalidate();
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float cx=w*0.5f,cy=h*0.5f,r=Math.min(w,h)*0.5f-dp(getContext(),1.5f);
            dst.set(cx-r,cy-r,cx+r,cy+r);

            c.save();
            clipPath.reset();
            clipPath.addCircle(cx,cy,r,Path.Direction.CW);
            c.clipPath(clipPath);
            if(bmp!=null){
                c.drawBitmap(bmp,null,dst,p);
            }else{
                p.setStyle(Paint.Style.FILL);
                p.setAlpha(255);
                p.setShader(new LinearGradient(0,dst.top,0,dst.bottom,
                    isQq?new int[]{0xFF69B8F8,0xFF2878D0}:new int[]{0xFF4CD696,0xFF149460},
                    null,Shader.TileMode.CLAMP));
                c.drawCircle(cx,cy,r,p);
                p.setShader(null);
                p.setColor(0xFFFFFFFF);
                p.setTypeface(tf);
                p.setFakeBoldText(true);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(r*0.92f);
                Paint.FontMetrics fm=p.getFontMetrics();
                c.drawText(fallback,cx,cy-(fm.ascent+fm.descent)*0.5f,p);
                p.setFakeBoldText(false);
            }
            c.restore();

            // White Aero specular ring
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(getContext(),1.8f));
            p.setColor(0xDDFFFFFF);
            c.drawCircle(cx,cy,r,p);
        }
    }

    /** Crisp blue (QQ) or emerald green (WeChat) rounded tag pill. */
    static final class ProviderPillView extends View {
        private final String label;
        private final boolean isQq;
        private final Typeface tf;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf=new RectF();

        ProviderPillView(Context c,boolean isQq,Typeface tf){
            super(c);this.isQq=isQq;this.label=isQq?"QQ登录":"微信登录";this.tf=tf;
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float r=h*0.5f;
            rf.set(1f,1f,w-1f,h-1f);
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            p.setShader(new LinearGradient(0,rf.top,0,rf.bottom,
                isQq?new int[]{0xFF3E9BF5,0xFF1D6ED6}:new int[]{0xFF2CC87C,0xFF119358},
                null,Shader.TileMode.CLAMP));
            c.drawRoundRect(rf,r,r,p);

            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.2f);
            p.setColor(0x88FFFFFF);
            c.drawRoundRect(rf,r,r,p);

            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            p.setTypeface(tf);
            p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(dp(getContext(),10.5f));
            Paint.FontMetrics fm=p.getFontMetrics();
            c.drawText(label,rf.centerX(),rf.centerY()-(fm.ascent+fm.descent)*0.5f,p);
            p.setFakeBoldText(false);
        }
    }
}
