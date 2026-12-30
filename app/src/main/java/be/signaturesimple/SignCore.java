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
  public static String safeFileName(String base){
    String s=clean(base).replaceAll("[^A-Za-z0-9._-]+","-");
    if(s.isEmpty())s="document"; if(s.length()>60)s=s.substring(0,60);
    return s;
  }
}
