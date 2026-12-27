package local.yuanbao.helper;

/** Dynamic theme- and resolution-independent visual element detector for the learning-record import list. Does not retain screenshots. */
public final class ImportPattern {
    public interface Pixels { int at(int x,int y); }

    static int luma(int c){return (((c>>16)&255)+((c>>8)&255)+(c&255))/3;}
    static int chroma(int c){
        int r=(c>>16)&255,g=(c>>8)&255,b=c&255;
        return Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b));
    }
    static boolean sameColor(int a,int b,int tol){
        return Math.abs(((a>>16)&255)-((b>>16)&255))<=tol
                &&Math.abs(((a>>8)&255)-((b>>8)&255))<=tol
                &&Math.abs((a&255)-(b&255))<=tol;
    }

    private static boolean hasRingEdge(Pixels pixels,int w,int h,int cx,int cy,int bgLuma){
        for(int dy=-3;dy<=3;dy++){
            int y=cy+dy;
            if(y<0||y>=h)continue;
            for(int dx=-3;dx<=3;dx++){
                int x=cx+dx;
                if(x<0||x>=w)continue;
                int p=pixels.at(x,y);
                if(Math.abs(luma(p)-bgLuma)>=22&&chroma(p)<=32)return true;
            }
        }
        return false;
    }

    public static int[] detectFirstRadio(int w,int h,int topAnchorY,Pixels pixels){
        if(w<320||h<500||pixels==null)return null;
        int yStart=Math.max((int)(h*0.14),topAnchorY>0?topAnchorY+(int)(h*0.035):(int)(h*0.16));
        int yEnd=(int)(h*0.80);
        int xLeft=Math.max(2,(int)(w*0.015));
        int xRight=Math.min(w-3,(int)(w*0.145));
        int bgSampleX=Math.max(1,(int)(w*0.012));
        int minD=Math.max(18,(int)(w*0.032));
        int maxD=Math.max(minD+8,(int)(w*0.095));
        int yStep=Math.max(1,h/1400);

        int bandStart=-1,bandEnd=-1;
        for(int y=yStart;y<=yEnd;y+=yStep){
            int bgLuma=luma(pixels.at(bgSampleX,y));
            int hits=0;
            for(int x=xLeft;x<=xRight;x++){
                int p=pixels.at(x,y);
                if(Math.abs(luma(p)-bgLuma)>=22&&chroma(p)<=32)hits++;
            }
            if(hits>=3){
                if(bandStart<0)bandStart=y;
                bandEnd=y;
            }else if(bandStart>=0){
                int[] found=checkRadioBand(pixels,w,h,bandStart,bandEnd,xLeft,xRight,bgSampleX,minD,maxD);
                if(found!=null)return found;
                bandStart=-1;
            }
        }
        if(bandStart>=0){
            return checkRadioBand(pixels,w,h,bandStart,bandEnd,xLeft,xRight,bgSampleX,minD,maxD);
        }
        return null;
    }

    private static int[] checkRadioBand(Pixels pixels,int w,int h,int y0,int y1,int xLeft,int xRight,int bgSampleX,int minD,int maxD){
        int bh=y1-y0+1;
        if(bh<minD||bh>maxD)return null;
        int x0=Integer.MAX_VALUE,x1=-1;
        for(int y=y0;y<=y1;y++){
            int bgLuma=luma(pixels.at(bgSampleX,y));
            for(int x=xLeft;x<=xRight;x++){
                int p=pixels.at(x,y);
                if(Math.abs(luma(p)-bgLuma)>=22&&chroma(p)<=32){
                    if(x<x0)x0=x;
                    if(x>x1)x1=x;
                }
            }
        }
        if(x1<x0)return null;
        int bw=x1-x0+1;
        if(bw<minD||bw>maxD)return null;
        if(bw*100<bh*72||bw*100>bh*138)return null;

        int cx=(x0+x1)/2,cy=(y0+y1)/2;
        int bg=pixels.at(bgSampleX,cy);
        int bgLuma=luma(bg);
        if(!sameColor(pixels.at(cx,cy),bg,20))return null;

        int sides=0;
        if(hasRingEdge(pixels,w,h,cx,y0+2,bgLuma))sides++;
        if(hasRingEdge(pixels,w,h,cx,y1-2,bgLuma))sides++;
        if(hasRingEdge(pixels,w,h,x0+2,cy,bgLuma))sides++;
        if(hasRingEdge(pixels,w,h,x1-2,cy,bgLuma))sides++;
        if(sides<3)return null;

        // Require a real problem card with text ink to the right of the radio circle.
        int cardX0=x1+(int)(w*0.04);
        int cardX1=Math.min(w-4,x1+(int)(w*0.58));
        int cardY0=cy;
        int cardY1=Math.min(h-4,cy+(int)(h*0.14));
        if(cardX1<=cardX0||cardY1<=cardY0)return null;
        int cardBgX=Math.min(w-4,x1+(int)(w*0.07));
        int cardBgY=Math.min(h-4,y0+(int)(h*0.01));
        int cardBgLuma=luma(pixels.at(cardBgX,cardBgY));
        int stepX=Math.max(1,(cardX1-cardX0)/16);
        int stepY=Math.max(1,(cardY1-cardY0)/12);
        int ink=0;
        for(int y=cardY0;y<=cardY1;y+=stepY){
            for(int x=cardX0;x<=cardX1;x+=stepX){
                if(Math.abs(luma(pixels.at(x,y))-cardBgLuma)>=35)ink++;
            }
        }
        if(ink<10)return null;
        return new int[]{cx,cy};
    }

    public static int[] detectEnabledImportButton(int w,int h,Pixels pixels){
        if(w<320||h<500||pixels==null)return null;
        int yStart=(int)(h*0.85);
        int yEnd=Math.min(h-2,(int)(h*0.992));
        int xStart=(int)(w*0.48);
        int xEnd=Math.min(w-2,(int)(w*0.99));
        int barLuma=luma(pixels.at((int)(w*0.46),(int)(h*0.95)));
        boolean lightTheme=barLuma>=140;
        int yStep=Math.max(2,h/700);
        int minRowHits=(int)(w*0.16);

        int bestY0=-1,bestY1=-1,curY0=-1;
        for(int y=yStart;y<=yEnd;y+=yStep){
            int hits=0;
            for(int x=xStart;x<=xEnd;x++){
                if(isEnabledFill(pixels.at(x,y),lightTheme))hits++;
            }
            if(hits>=minRowHits){
                if(curY0<0)curY0=y;
                if(y-curY0>bestY1-bestY0){bestY0=curY0;bestY1=y;}
            }else{
                curY0=-1;
            }
        }
        if(bestY0<0)return null;
        int bh=bestY1-bestY0+1;
        if(bh<(int)(h*0.025)||bh>(int)(h*0.11))return null;

        int midY=(bestY0+bestY1)/2;
        int bx0=Integer.MAX_VALUE,bx1=-1;
        for(int x=xStart;x<=xEnd;x++){
            if(isEnabledFill(pixels.at(x,midY),lightTheme)){
                if(x<bx0)bx0=x;
                if(x>bx1)bx1=x;
            }
        }
        if(bx1<bx0)return null;
        int bw=bx1-bx0+1;
        if(bw<(int)(w*0.20)||bw>(int)(w*0.58))return null;

        // Confirm contrasting label pixels inside the central 60% of the pill.
        int tx0=bx0+bw/5,tx1=bx1-bw/5;
        int ty0=bestY0+bh/4,ty1=bestY1-bh/4;
        int textHits=0;
        for(int y=ty0;y<=ty1;y+=Math.max(1,bh/20)){
            for(int x=tx0;x<=tx1;x+=Math.max(1,bw/40)){
                int l=luma(pixels.at(x,y));
                if(lightTheme?l>=180:l<=75)textHits++;
            }
        }
        if(textHits<4)return null;
        return new int[]{(bx0+bx1)/2,midY};
    }

    private static boolean isEnabledFill(int p,boolean lightTheme){
        int l=luma(p);
        return chroma(p)<=28&&(lightTheme?l<=55:l>=205);
    }
}
