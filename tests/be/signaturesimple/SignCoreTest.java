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
    // Placement libre : bornes, taille, page
    ok(SignCore.clampW(0.01f)==SignCore.MIN_W_FRAC && SignCore.clampW(2f)==SignCore.MAX_W_FRAC,"clampW");
    ok(SignCore.clampPage(-1,5)==0 && SignCore.clampPage(9,5)==4 && SignCore.clampPage(2,0)==0,"clampPage");
    float[] r=SignCore.rectFor(595,842,0.5f,0.5f,0.42f);
    ok(Math.abs(r[0]+r[2]/2-297.5f)<1 && Math.abs(r[1]+r[3]/2-421f)<1,"rect center");
    float[] edge=SignCore.rectFor(595,842,0f,1f,0.8f);
    ok(edge[0]>=0 && edge[0]+edge[2]<=595 && edge[1]+edge[3]+SignCore.CAPTION_H<=842,"rect clamped");
    float[] tiny=SignCore.rectFor(300,300,1f,0f,0.15f);
    ok(tiny[0]>=0 && tiny[0]+tiny[2]<=300 && tiny[1]>=0,"rect small page");
    // Défaut multi-signataires : positions distinctes, dans la page
    float[] c0=SignCore.defaultCenter(595,842,0), c1=SignCore.defaultCenter(595,842,1),
            c2=SignCore.defaultCenter(595,842,2);
    ok(c1[0]<c0[0],"default second left of first");
    ok(c2[1]<c0[1]||c2[0]!=c0[0],"default third distinct");
    for(float[] c:new float[][]{c0,c1,c2}){
      float[] rr=SignCore.rectFor(595,842,c[0],c[1],SignCore.DEF_W_FRAC);
      ok(rr[0]>=0 && rr[0]+rr[2]<=595 && rr[1]+rr[3]+SignCore.CAPTION_H<=842,"default in page");
    }
    // Multi-signataires : historique une entrée, noms joints
    ok(!SignCore.canExport(0) && SignCore.canExport(1) && SignCore.canExport(3),"canExport");
    ok(SignCore.joinSigners(Arrays.asList("David"," Marianne ")).equals("David, Marianne"),"join");
    String hm=SignCore.historyLineMulti("devis.pdf",Arrays.asList("David","Marianne"),456L);
    ok(hm.equals("456\tdevis.pdf\tDavid, Marianne"),"history multi");
    System.out.println("Tests OK: "+n);
  }
}
