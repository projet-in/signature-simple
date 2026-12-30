package be.signaturesimple;
import java.util.*;
public final class SignCore {
  private SignCore(){}
  public static String cleanName(String s){ if(s==null) return ""; return s.trim().replaceAll("\\s+"," "); }
  public static boolean validName(String s){ String n=cleanName(s); return n.length()>=2 && n.length()<=80; }
  public static List<String> addPerson(List<String> in,String name){
    List<String> out=new ArrayList<>(); String n=cleanName(name);
    for(String p:in) if(validName(p)&&!containsIgnoreCase(out,p)) out.add(cleanName(p));
    if(validName(n)&&!containsIgnoreCase(out,n)) out.add(n);
    Collections.sort(out,String.CASE_INSENSITIVE_ORDER); return out;
  }
  static boolean containsIgnoreCase(List<String> l,String v){ for(String x:l) if(x.equalsIgnoreCase(v)) return true; return false; }
  public static String encodeList(List<String> l){ StringBuilder b=new StringBuilder(); for(String s:l){ if(b.length()>0)b.append('\n'); b.append(s.replace("\n"," ")); } return b.toString(); }
  public static List<String> decodeList(String s){ List<String> o=new ArrayList<>(); if(s==null)return o; for(String p:s.split("\n")) if(!p.trim().isEmpty())o.add(p.trim()); return o; }
  public static String historyLine(String doc,String signer,long when){
    return when+"\t"+clean(doc)+"\t"+clean(signer);
  }
  static String clean(String s){ return s==null?"":s.replace("\t"," ").replace("\n"," ").trim(); }
  public static List<String> addHistory(List<String> in,String line,int max){
    List<String> o=new ArrayList<>(); o.add(line); for(String s:in) if(o.size()<max)o.add(s); return o;
  }
  /** Placement bas de page : retourne {x,y,w,h} dans la page, signature à droite avec marge. */
  public static float[] placement(float pageW,float pageH){
    float margin=Math.max(24f,pageW*0.06f);
    float w=Math.min(pageW*0.42f,pageW-2*margin);
    float h=w*0.42f;
    float x=pageW-margin-w;
    float y=pageH-margin-h-54f; // place pour nom/date/mention sous la signature
    if(y<margin) y=margin;
    return new float[]{x,y,w,h};
  }
  public static boolean canSign(boolean hasDoc,String signer,boolean hasSignature){
    return hasDoc && validName(signer) && hasSignature;
  }
  // ---- Placement libre + plusieurs signataires (1.1.0) ----
  public static final float MIN_W_FRAC=0.15f, MAX_W_FRAC=0.80f, DEF_W_FRAC=0.42f;
  public static final float SIG_ASPECT=0.42f;   // hauteur signature / largeur
  public static final float CAPTION_H=58f;      // nom + date + mentions sous la signature (pt)
  public static float clampW(float wFrac){ return Math.max(MIN_W_FRAC,Math.min(MAX_W_FRAC,wFrac)); }
  public static int clampPage(int page,int pageCount){
    if(pageCount<=0) return 0; return Math.max(0,Math.min(pageCount-1,page));
  }
  /** Rect {x,y,w,h} de la signature seule, centré sur (cx,cy) en fractions de page,
   *  borné pour que signature + légende restent dans la page. */
  public static float[] rectFor(float pageW,float pageH,float cx,float cy,float wFrac){
    float w=clampW(wFrac)*pageW, h=w*SIG_ASPECT;
    float x=cx*pageW-w/2f, y=cy*pageH-h/2f;
    float margin=Math.min(12f,pageW*0.03f);
    x=Math.max(margin,Math.min(pageW-margin-w,x));
    y=Math.max(margin,Math.min(pageH-margin-CAPTION_H-h,y));
    if(y<margin)y=margin;
    return new float[]{x,y,w,h};
  }
  /** Centre par défaut (fractions) du n-ième signataire : bas de page, de droite
   *  à gauche puis rangée au-dessus, pour éviter les chevauchements. */
  public static float[] defaultCenter(float pageW,float pageH,int index){
    float[] base=placement(pageW,pageH);
    float stepX=base[2]+24f, stepY=base[3]+CAPTION_H+18f;
    int perRow=Math.max(1,(int)((pageW-24f)/stepX));
    int col=index%perRow, row=index/perRow;
    float x=base[0]-col*stepX, y=base[1]-row*stepY;
    if(y<12f)y=12f;
    return new float[]{(x+base[2]/2f)/pageW,(y+base[3]/2f)/pageH};
  }
  public static boolean canExport(int placedCount){ return placedCount>0; }
  public static String joinSigners(List<String> names){
    StringBuilder b=new StringBuilder();
    for(String n:names){ String c=cleanName(n); if(c.isEmpty())continue;
      if(b.length()>0)b.append(", "); b.append(c); }
    return b.toString();
  }
  public static String historyLineMulti(String doc,List<String> signers,long when){
    return historyLine(doc,joinSigners(signers),when);
  }
  public static String safeFileName(String base){
    String s=clean(base).replaceAll("[^A-Za-z0-9._-]+","-");
    if(s.isEmpty())s="document"; if(s.length()>60)s=s.substring(0,60);
    return s;
  }
}
