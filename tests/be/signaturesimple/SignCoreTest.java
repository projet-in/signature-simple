package be.signaturesimple;
import java.util.*;
public class SignCoreTest{
  static int n=0; static void ok(boolean c,String m){ n++; if(!c) throw new AssertionError(m); }
  public static void main(String[] a){
    ok(SignCore.cleanName("  David   De Vroe ").equals("David De Vroe"),"clean");
    ok(!SignCore.validName("D"),"short"); ok(SignCore.validName("Marie"),"valid");
    List<String> p=SignCore.addPerson(Arrays.asList("bob","Alice"),"alice");
    ok(p.size()==2 && p.get(0).equals("Alice"),"dedupe sort");
    p=SignCore.addPerson(p,"  Zoé  Martin "); ok(p.size()==3,"add");
    ok(SignCore.decodeList(SignCore.encodeList(p)).equals(p),"roundtrip");
    String h=SignCore.historyLine("devis\t1.pdf","David",123L);
    ok(h.equals("123\tdevis 1.pdf\tDavid"),"history line");
    List<String> hist=SignCore.addHistory(Arrays.asList("a","b"),"c",2);
    ok(hist.equals(Arrays.asList("c","a")),"history cap");
    float[] pl=SignCore.placement(595,842);
    ok(pl[0]>0 && pl[0]+pl[2]<=595 && pl[1]>0 && pl[1]+pl[3]+54<=842,"placement A4");
    float[] small=SignCore.placement(300,300);
    ok(small[0]>=0 && small[0]+small[2]<=300,"placement small");
    ok(SignCore.canSign(true,"David",true),"can");
    ok(!SignCore.canSign(true,"David",false),"no sig");
    ok(!SignCore.canSign(false,"David",true),"no doc");
    ok(SignCore.safeFileName("devis été/2026").equals("devis-t-2026"),"safe");
    System.out.println("Tests OK: "+n);
  }
}
