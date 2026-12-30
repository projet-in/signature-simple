package be.signaturesimple;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.pdf.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
  static final int PICK=42;
  SharedPreferences prefs;
  List<String> persons=new ArrayList<>(), history=new ArrayList<>();
  Spinner spinner; TextView docLabel, histView, status, pageLabel, placedLabel;
  EditText newPerson, blankText;
  Pad pad; Preview preview; SeekBar sizeBar; ScrollView scroll; View signerTitle;
  byte[] docBytes; String docName="document", docMime="", docText="";
  File lastPdf;
  // Pages rendues en image (aperçu placement + export), tailles PDF en points.
  List<Bitmap> pageBitmaps=new ArrayList<>();
  List<int[]> pageSizes=new ArrayList<>();
  boolean docLoading=false;

  static class Placed{
    String name; Bitmap sig; long when; int page; float cx, cy, wFrac;
  }
  final List<Placed> placed=new ArrayList<>();
  Placed pending; // signature tracée en cours de placement, pas encore validée

  int dp(int v){ return Math.round(v*getResources().getDisplayMetrics().density); }

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    prefs=getSharedPreferences("sig",MODE_PRIVATE);
    persons=SignCore.decodeList(prefs.getString("persons",""));
    history=SignCore.decodeList(prefs.getString("history",""));

    scroll=new ScrollView(this);
    LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(16),dp(16),dp(16),dp(24));
    scroll.addView(root);

    root.addView(tv("Signature simple",26,true));
    TextView warn=tv("Signature électronique SIMPLE uniquement — pas une signature qualifiée itsme/eID, valeur juridique plus faible. Chacun signe pour lui-même : ne signez jamais à la place d'autrui. Tout reste sur ce téléphone, aucun envoi.",14,false);
    warn.setTextColor(0xFF8D6E00); root.addView(warn);

    root.addView(tv("1. Document",19,true));
    docLabel=tv("Aucun document choisi",15,false); root.addView(docLabel);
    root.addView(btn("Choisir un PDF ou une image",v->pick()));
    blankText=new EditText(this); blankText.setHint("…ou texte d'un document vierge");
    blankText.setMinLines(3); blankText.setGravity(Gravity.TOP);
    root.addView(blankText);
    root.addView(btn("Utiliser ce texte comme document",v->{
      String t=blankText.getText().toString();
      if(t.trim().isEmpty()){ toast("Écrivez d'abord un texte"); return; }
      docBytes=null; docMime="text/plain"; docName="document-texte"; docText=t;
      docLabel.setText("Document : texte saisi ("+t.length()+" caractères)");
      resetSignatures(); renderTextPage();
    }));

    signerTitle=tv("2. Signataire",19,true); root.addView(signerTitle);
    spinner=new Spinner(this); root.addView(spinner);
    LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
    newPerson=new EditText(this); newPerson.setHint("Nom de la personne");
    row.addView(newPerson,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
    Button add=new Button(this); add.setText("Ajouter");
    add.setOnClickListener(v->{
      String n=newPerson.getText().toString();
      if(!SignCore.validName(n)){ toast("Nom trop court"); return; }
      persons=SignCore.addPerson(persons,n); save(); refreshPersons(SignCore.cleanName(n));
      newPerson.setText(""); toast("Personne enregistrée sur ce téléphone");
    });
    row.addView(add); root.addView(row);

    root.addView(tv("3. Signature au doigt",19,true));
    pad=new Pad(this);
    root.addView(pad,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(200)));
    root.addView(btn("Effacer / recommencer",v->pad.clear()));

    root.addView(tv("4. Placement sur le document",19,true));
    root.addView(tv("Touchez/glissez l'endroit exact où poser la signature. Sans déplacement : bas de la dernière page.",14,false));
    root.addView(btn("Placer la signature sur le document ↓",v->startPlacement()));
    preview=new Preview(this);
    root.addView(preview,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(320)));
    LinearLayout pageRow=new LinearLayout(this); pageRow.setOrientation(LinearLayout.HORIZONTAL);
    pageRow.setGravity(Gravity.CENTER_VERTICAL);
    Button prev=new Button(this); prev.setText("◀ Page"); prev.setAllCaps(false);
    prev.setOnClickListener(v->changePage(-1));
    pageLabel=tv("Page –/–",15,false); pageLabel.setGravity(Gravity.CENTER);
    Button next=new Button(this); next.setText("Page ▶"); next.setAllCaps(false);
    next.setOnClickListener(v->changePage(1));
    pageRow.addView(prev,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
    pageRow.addView(pageLabel,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
    pageRow.addView(next,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
    root.addView(pageRow);
    LinearLayout sizeRow=new LinearLayout(this); sizeRow.setOrientation(LinearLayout.HORIZONTAL);
    sizeRow.setGravity(Gravity.CENTER_VERTICAL);
    Button minus=new Button(this); minus.setText("Taille −"); minus.setAllCaps(false);
    minus.setOnClickListener(v->setSize((pending==null?SignCore.DEF_W_FRAC:pending.wFrac)-0.05f));
    sizeBar=new SeekBar(this);
    sizeBar.setMax(65); // 15 % → 80 % de la largeur de page
    sizeBar.setProgress(Math.round((SignCore.DEF_W_FRAC-SignCore.MIN_W_FRAC)*100));
    sizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
      public void onProgressChanged(SeekBar s,int p,boolean fromUser){
        if(fromUser&&pending!=null){ pending.wFrac=SignCore.clampW(SignCore.MIN_W_FRAC+p/100f); preview.invalidate(); }
      }
      public void onStartTrackingTouch(SeekBar s){}
      public void onStopTrackingTouch(SeekBar s){}
    });
    Button plus=new Button(this); plus.setText("Taille +"); plus.setAllCaps(false);
    plus.setOnClickListener(v->setSize((pending==null?SignCore.DEF_W_FRAC:pending.wFrac)+0.05f));
    sizeRow.addView(minus);
    sizeRow.addView(sizeBar,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
    sizeRow.addView(plus);
    root.addView(sizeRow);

    root.addView(tv("5. Valider / exporter",19,true));
    placedLabel=tv("Aucune signature validée sur ce document.",15,false); root.addView(placedLabel);
    status=tv("",15,false); root.addView(status);
    root.addView(btn("Ajouter un signataire (signature suivante)",v->addSigner()));
    root.addView(btn("Terminer et exporter le PDF",v->finishExport()));
    root.addView(btn("Recommencer les signatures de ce document",v->{
      resetSignatures(); pad.clear(); status.setText("Signatures effacées, document conservé.");
    }));
    root.addView(btn("Partager le dernier PDF signé",v->share()));

    root.addView(tv("Historique local",19,true));
    histView=tv("",14,false); root.addView(histView);
    refreshPersons(null); refreshHistory(); refreshPlaced();
    setContentView(scroll);
  }

  TextView tv(String s,int sp,boolean bold){
    TextView t=new TextView(this); t.setText(s); t.setTextSize(sp);
    if(bold){ t.setTypeface(Typeface.DEFAULT_BOLD); t.setPadding(0,dp(18),0,dp(6)); }
    else t.setPadding(0,dp(4),0,dp(4));
    return t;
  }
  Button btn(String s,View.OnClickListener l){
    Button b=new Button(this); b.setText(s); b.setAllCaps(false);
    b.setOnClickListener(l);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(
      ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.topMargin=dp(6); lp.bottomMargin=dp(6); b.setLayoutParams(lp);
    return b;
  }
  void toast(String s){ Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
  void save(){ prefs.edit().putString("persons",SignCore.encodeList(persons))
      .putString("history",SignCore.encodeList(history)).apply(); }
  void refreshPersons(String select){
    List<String> items=persons.isEmpty()?Arrays.asList("(ajoutez une personne)"):persons;
    spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,items));
    if(select!=null){ int i=persons.indexOf(select); if(i>=0)spinner.setSelection(i); }
  }
  void refreshHistory(){
    if(history.isEmpty()){ histView.setText("Aucun document signé pour le moment."); return; }
    StringBuilder sb=new StringBuilder(); SimpleDateFormat f=new SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.FRANCE);
    for(String h:history){ String[] p=h.split("\t",3);
      if(p.length==3){ try{ sb.append("• ").append(p[1]).append(" — ").append(p[2])
        .append(" — ").append(f.format(new Date(Long.parseLong(p[0])))).append("\n"); }catch(Exception ignored){} } }
    histView.setText(sb.toString());
  }
  String signer(){ Object o=spinner.getSelectedItem(); return o==null?"":o.toString(); }
  boolean hasDoc(){ return !pageBitmaps.isEmpty(); }

  void resetSignatures(){
    placed.clear(); pending=null;
    if(preview!=null){ preview.invalidate(); }
    refreshPlaced(); refreshPageLabel();
  }
  void refreshPlaced(){
    if(placedLabel==null)return;
    if(placed.isEmpty()&&pending==null){
      placedLabel.setText("Aucune signature validée sur ce document."); return;
    }
    StringBuilder sb=new StringBuilder();
    if(!placed.isEmpty()){
      List<String> names=new ArrayList<>(); for(Placed p:placed)names.add(p.name);
      sb.append(placed.size()).append(" signature(s) validée(s) : ")
        .append(SignCore.joinSigners(names)).append(".");
    }
    if(pending!=null){
      if(sb.length()>0)sb.append("\n");
      sb.append("En cours de placement : ").append(pending.name)
        .append(" (page ").append(pending.page+1).append(").");
    }
    placedLabel.setText(sb.toString());
  }
  void refreshPageLabel(){
    if(pageLabel==null)return;
    if(pageBitmaps.isEmpty()){ pageLabel.setText("Page –/–"); return; }
    int cur=pending!=null?pending.page:pageBitmaps.size()-1;
    pageLabel.setText("Page "+(cur+1)+"/"+pageBitmaps.size());
  }

  void pick(){
    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
    i.addCategory(Intent.CATEGORY_OPENABLE);
    i.setType("*/*"); i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/*"});
    startActivityForResult(i,PICK);
  }
  @Override protected void onActivityResult(int req,int res,Intent data){
    super.onActivityResult(req,res,data);
    if(req!=PICK||res!=RESULT_OK||data==null||data.getData()==null)return;
    Uri uri=data.getData();
    docLoading=true; status.setText("Lecture du document…");
    new Thread(()->{
      try{
        ByteArrayOutputStream bos=new ByteArrayOutputStream();
        try(InputStream in=getContentResolver().openInputStream(uri)){
          byte[] buf=new byte[8192]; int n; while((n=in.read(buf))>0)bos.write(buf,0,n);
        }
        String name=queryName(uri); String mime=getContentResolver().getType(uri);
        byte[] bytes=bos.toByteArray();
        List<Bitmap> pages=new ArrayList<>(); List<int[]> sizes=new ArrayList<>();
        if(mime!=null&&mime.startsWith("image/")){
          Bitmap img=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
          if(img==null)throw new IOException("Image illisible");
          pages.add(img);
          sizes.add(new int[]{595,Math.max(300,595*img.getHeight()/Math.max(1,img.getWidth()))});
        } else {
          File tmp=new File(getCacheDir(),"in.pdf");
          try(FileOutputStream o=new FileOutputStream(tmp)){ o.write(bytes); }
          try(ParcelFileDescriptorHolder h=new ParcelFileDescriptorHolder(tmp)){
            PdfRenderer r=new PdfRenderer(h.fd);
            for(int i=0;i<r.getPageCount();i++){
              PdfRenderer.Page p=r.openPage(i);
              int w=1240, hh=Math.max(200,w*p.getHeight()/Math.max(1,p.getWidth()));
              Bitmap bmp=Bitmap.createBitmap(w,hh,Bitmap.Config.ARGB_8888);
              bmp.eraseColor(Color.WHITE);
              p.render(bmp,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
              p.close(); pages.add(bmp); sizes.add(new int[]{595,595*hh/w});
            }
            r.close();
          }
          if(pages.isEmpty())throw new IOException("PDF sans page");
        }
        runOnUiThread(()->{
          docBytes=bytes; docName=name; docMime=mime==null?"":mime; docLoading=false;
          pageBitmaps=pages; pageSizes=sizes;
          docLabel.setText("Document : "+name+" ("+Math.max(1,bytes.length/1024)+" Ko, "
            +pages.size()+" page(s))");
          resetSignatures(); status.setText("");
          preview.requestLayout(); preview.invalidate();
        });
      }catch(Exception e){ runOnUiThread(()->{ docLoading=false;
        toast("Lecture impossible : "+e.getMessage()); status.setText(""); }); }
    }).start();
  }
  String queryName(Uri uri){
    try(Cursor c=getContentResolver().query(uri,null,null,null,null)){
      if(c!=null&&c.moveToFirst()){ int i=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
        if(i>=0&&c.getString(i)!=null)return c.getString(i); }
    }catch(Exception ignored){}
    return "document";
  }
  void renderTextPage(){
    int w=1240,h=1754;
    Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
    Canvas c=new Canvas(bmp); c.drawColor(Color.WHITE);
    Paint tp=new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(Color.BLACK); tp.setTextSize(30);
    drawWrapped(c,docText,tp,88,134,w-176,h-460);
    pageBitmaps=new ArrayList<>(Arrays.asList(bmp));
    pageSizes=new ArrayList<>(Arrays.asList(new int[]{595,842}));
    preview.requestLayout(); preview.invalidate();
  }

  // ---- Placement ----
  void startPlacement(){
    if(docLoading){ toast("Document en cours de lecture…"); return; }
    if(!SignCore.canSign(hasDoc(),signer(),pad.hasInk())){
      toast(!hasDoc()?"Choisissez d'abord un document":
        !SignCore.validName(signer())?"Ajoutez/sélectionnez le signataire":"Dessinez la signature");
      return;
    }
    Placed p=new Placed();
    p.name=signer(); p.sig=pad.bitmap(); p.when=System.currentTimeMillis();
    p.page=pageBitmaps.size()-1; p.wFrac=SignCore.DEF_W_FRAC;
    int[] sz=pageSizes.get(p.page);
    float[] center=SignCore.defaultCenter(sz[0],sz[1],placed.size());
    p.cx=center[0]; p.cy=center[1];
    pending=p;
    sizeBar.setProgress(Math.round((p.wFrac-SignCore.MIN_W_FRAC)*100));
    refreshPlaced(); refreshPageLabel();
    preview.requestLayout(); preview.invalidate();
    status.setText("Glissez la signature à l'endroit voulu (page "+(p.page+1)
      +"), ajustez la taille, puis « Ajouter un signataire » ou « Terminer et exporter ».");
    scroll.post(()->scroll.smoothScrollTo(0,Math.max(0,preview.getTop()-dp(60))));
  }
  void changePage(int delta){
    if(pageBitmaps.isEmpty()){ toast("Choisissez d'abord un document"); return; }
    if(pending==null){ toast("Placez d'abord la signature (étape 4)"); return; }
    pending.page=SignCore.clampPage(pending.page+delta,pageBitmaps.size());
    refreshPlaced(); refreshPageLabel();
    preview.requestLayout(); preview.invalidate();
  }
  void setSize(float wFrac){
    if(pending==null){ toast("Placez d'abord la signature (étape 4)"); return; }
    pending.wFrac=SignCore.clampW(wFrac);
    sizeBar.setProgress(Math.round((pending.wFrac-SignCore.MIN_W_FRAC)*100));
    preview.invalidate();
  }
  boolean validatePending(){
    if(pending==null)return false;
    pending.when=System.currentTimeMillis();
    placed.add(pending); pending=null;
    refreshPlaced(); refreshPageLabel(); preview.invalidate();
    return true;
  }
  void addSigner(){
    if(pending==null){
      toast(placed.isEmpty()?"Tracez puis placez la première signature (étapes 3-4)"
        :"Sélectionnez la personne suivante, tracez et placez sa signature");
      return;
    }
    String who=pending.name;
    validatePending(); pad.clear();
    status.setText("Signature de "+who+" validée ("+placed.size()
      +" au total). Sélectionnez le signataire suivant, tracez, placez — ou terminez et exportez.");
    scroll.post(()->scroll.smoothScrollTo(0,Math.max(0,signerTitle.getTop()-dp(12))));
  }
  void finishExport(){
    validatePending();
    if(!SignCore.canExport(placed.size())){
      toast("Tracez puis placez au moins une signature (étapes 3-4)"); return;
    }
    status.setText("Création du PDF…");
    final List<Placed> all=new ArrayList<>(placed);
    final List<Bitmap> pages=new ArrayList<>(pageBitmaps);
    final List<int[]> sizes=new ArrayList<>(pageSizes);
    final String name=docName;
    new Thread(()->{
      try{
        File out=buildPdf(all,pages,sizes,name);
        long now=System.currentTimeMillis();
        List<String> names=new ArrayList<>(); for(Placed p:all)names.add(p.name);
        history=SignCore.addHistory(history,SignCore.historyLineMulti(name,names,now),100);
        runOnUiThread(()->{ lastPdf=out; save(); refreshHistory();
          placed.clear(); pending=null; pad.clear(); refreshPlaced(); refreshPageLabel();
          preview.invalidate();
          status.setText("PDF signé créé : "+out.getName()+" ("+all.size()
            +" signature(s)). Signature simple, pas qualifiée itsme/eID.");
          share();
        });
      }catch(Exception e){ runOnUiThread(()->status.setText("Échec : "+e.getMessage())); }
    }).start();
  }

  File buildPdf(List<Placed> all,List<Bitmap> pages,List<int[]> sizes,String name) throws Exception {
    PdfDocument doc=new PdfDocument();
    SimpleDateFormat f=new SimpleDateFormat("dd/MM/yyyy 'à' HH:mm",Locale.FRANCE);
    for(int i=0;i<sizes.size();i++){
      int pw=sizes.get(i)[0], ph=sizes.get(i)[1];
      PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(pw,ph,i+1).create());
      Canvas c=page.getCanvas(); c.drawColor(Color.WHITE);
      c.drawBitmap(pages.get(i),null,new RectF(0,0,pw,ph),new Paint(Paint.FILTER_BITMAP_FLAG));
      for(Placed p:all) if(p.page==i) drawSignature(c,p,pw,ph,f);
      doc.finishPage(page);
    }
    File dir=new File(getExternalFilesDir(null),"signes"); dir.mkdirs();
    String base=SignCore.safeFileName(name.replaceAll("\\.[^.]+$",""));
    File out=new File(dir,base+"-signe.pdf");
    try(FileOutputStream o=new FileOutputStream(out)){ doc.writeTo(o); }
    doc.close();
    return out;
  }
  void drawSignature(Canvas c,Placed p,int pw,int ph,SimpleDateFormat f){
    float[] r=SignCore.rectFor(pw,ph,p.cx,p.cy,p.wFrac);
    Paint box=new Paint(); box.setColor(0xFFF7F3E8);
    c.drawRect(r[0]-8,r[1]-8,r[0]+r[2]+8,r[1]+r[3]+58,box);
    c.drawBitmap(p.sig,null,new RectF(r[0],r[1],r[0]+r[2],r[1]+r[3]),
      new Paint(Paint.FILTER_BITMAP_FLAG));
    Paint tp=new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(Color.BLACK);
    float fs=Math.max(7f,Math.min(11f,r[2]*0.055f));
    tp.setTextSize(fs);
    c.drawText(p.name+" — "+f.format(new Date(p.when)),r[0],r[1]+r[3]+18,tp);
    tp.setTextSize(Math.max(6f,fs-2f)); tp.setColor(0xFF555555);
    c.drawText("Signé électroniquement (signature simple)",r[0],r[1]+r[3]+34,tp);
    c.drawText("Pas une signature qualifiée itsme/eID",r[0],r[1]+r[3]+48,tp);
  }
  void drawWrapped(Canvas c,String text,Paint p,float x,float y,float maxW,float maxY){
    float lh=p.getTextSize()*1.45f;
    for(String para:text.split("\n")){
      String line="";
      for(String w:para.split(" ")){
        String t=line.isEmpty()?w:line+" "+w;
        if(p.measureText(t)>maxW&&!line.isEmpty()){ c.drawText(line,x,y,p); y+=lh; line=w; if(y>maxY)return; }
        else line=t;
      }
      c.drawText(line,x,y,p); y+=lh; if(y>maxY)return;
    }
  }
  void share(){
    if(lastPdf==null||!lastPdf.exists()){ toast("Signez d'abord un document"); return; }
    Uri uri=Uri.parse("content://be.signaturesimple.files/"+Uri.encode(lastPdf.getName()));
    Intent i=new Intent(Intent.ACTION_SEND);
    i.setType("application/pdf"); i.putExtra(Intent.EXTRA_STREAM,uri);
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    startActivity(Intent.createChooser(i,"Partager le PDF signé"));
  }

  static class ParcelFileDescriptorHolder implements Closeable{
    final android.os.ParcelFileDescriptor fd;
    ParcelFileDescriptorHolder(File f)throws Exception{
      fd=android.os.ParcelFileDescriptor.open(f,android.os.ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public void close()throws IOException{ fd.close(); }
  }

  // Aperçu de la page de pose : glisser la signature en cours, les signatures
  // déjà validées sur cette page restent visibles.
  class Preview extends View{
    float grabDx, grabDy; boolean dragging=false;
    Preview(Context c){ super(c); setBackgroundColor(0xFFE8E4DA); }
    int curPage(){ return pending!=null?pending.page
      :(pageBitmaps.isEmpty()?0:pageBitmaps.size()-1); }
    @Override protected void onMeasure(int wSpec,int hSpec){
      int w=MeasureSpec.getSize(wSpec);
      int h=dp(320);
      if(!pageBitmaps.isEmpty()){
        int[] sz=pageSizes.get(Math.min(curPage(),pageSizes.size()-1));
        h=Math.round(w*(float)sz[1]/Math.max(1,sz[0]));
        int maxH=Math.round(getResources().getDisplayMetrics().heightPixels*0.72f);
        h=Math.max(dp(220),Math.min(h,maxH));
      }
      setMeasuredDimension(w,h);
    }
    // Rectangle d'affichage de la page dans la vue (letterbox), en pixels vue.
    RectF fitRect(){
      if(pageBitmaps.isEmpty())return new RectF(0,0,getWidth(),getHeight());
      int[] sz=pageSizes.get(Math.min(curPage(),pageSizes.size()-1));
      float scale=Math.min(getWidth()/(float)sz[0],getHeight()/(float)sz[1]);
      float w=sz[0]*scale, h=sz[1]*scale;
      return new RectF((getWidth()-w)/2f,(getHeight()-h)/2f,(getWidth()+w)/2f,(getHeight()+h)/2f);
    }
    RectF sigRectView(Placed p,RectF fit){
      int[] sz=pageSizes.get(p.page);
      float[] r=SignCore.rectFor(sz[0],sz[1],p.cx,p.cy,p.wFrac);
      float sx=fit.width()/sz[0], sy=fit.height()/sz[1];
      return new RectF(fit.left+r[0]*sx,fit.top+r[1]*sy,
        fit.left+(r[0]+r[2])*sx,fit.top+(r[1]+r[3])*sy);
    }
    @Override protected void onDraw(Canvas c){
      super.onDraw(c);
      Paint hint=new Paint(Paint.ANTI_ALIAS_FLAG); hint.setColor(0xFF777777);
      hint.setTextSize(dp(15));
      if(pageBitmaps.isEmpty()){
        c.drawText("Aperçu du document après choix (étape 1)",dp(16),getHeight()/2f,hint);
        return;
      }
      RectF fit=fitRect();
      Paint border=new Paint(); border.setStyle(Paint.Style.STROKE);
      border.setColor(0xFF999999); border.setStrokeWidth(2f);
      c.drawBitmap(pageBitmaps.get(curPage()),null,fit,new Paint(Paint.FILTER_BITMAP_FLAG));
      c.drawRect(fit,border);
      SimpleDateFormat f=new SimpleDateFormat("dd/MM/yyyy 'à' HH:mm",Locale.FRANCE);
      for(Placed p:placed) if(p.page==curPage()) drawPlaced(c,p,fit,f,false);
      if(pending!=null&&pending.page==curPage()) drawPlaced(c,pending,fit,f,true);
      else if(pending==null){
        hint.setColor(0xFF555555);
        c.drawText("Tracez (étape 3) puis « Placer la signature »",fit.left+dp(10),fit.top+dp(24),hint);
      }
    }
    void drawPlaced(Canvas c,Placed p,RectF fit,SimpleDateFormat f,boolean active){
      RectF r=sigRectView(p,fit);
      float caption=Math.max(dp(26),r.width()*0.24f);
      Paint box=new Paint(); box.setColor(0xE6F7F3E8);
      c.drawRect(r.left-4,r.top-4,r.right+4,r.bottom+caption,box);
      if(active){
        Paint sel=new Paint(); sel.setStyle(Paint.Style.STROKE);
        sel.setColor(0xFF1A237E); sel.setStrokeWidth(dp(2));
        c.drawRect(r.left-4,r.top-4,r.right+4,r.bottom+caption,sel);
      }
      c.drawBitmap(p.sig,null,r,new Paint(Paint.FILTER_BITMAP_FLAG));
      Paint tp=new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(Color.BLACK);
      float fs=Math.max(dp(9),Math.min(dp(13),r.width()*0.055f));
      tp.setTextSize(fs);
      c.drawText(p.name+" — "+f.format(new Date(p.when)),r.left,r.bottom+fs+2,tp);
      tp.setTextSize(Math.max(dp(8),fs-2)); tp.setColor(0xFF555555);
      c.drawText("Signature simple",r.left,r.bottom+2*fs+4,tp);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
      if(pending==null||pageBitmaps.isEmpty())return false;
      RectF fit=fitRect();
      switch(e.getActionMasked()){
        case MotionEvent.ACTION_DOWN: {
          if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
          RectF r=sigRectView(pending,fit);
          float cxv=(r.left+r.right)/2f, cyv=(r.top+r.bottom)/2f;
          if(r.contains(e.getX(),e.getY())){ grabDx=e.getX()-cxv; grabDy=e.getY()-cyv; }
          else { grabDx=0; grabDy=0; moveTo(e.getX(),e.getY(),fit); }
          dragging=true; invalidate(); return true;
        }
        case MotionEvent.ACTION_MOVE:
          if(dragging){ moveTo(e.getX()-grabDx,e.getY()-grabDy,fit); invalidate(); }
          return true;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          dragging=false;
          if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
          refreshPlaced();
          return true;
        default: return true;
      }
    }
    void moveTo(float vx,float vy,RectF fit){
      pending.cx=(vx-fit.left)/Math.max(1f,fit.width());
      pending.cy=(vy-fit.top)/Math.max(1f,fit.height());
      pending.cx=Math.max(0f,Math.min(1f,pending.cx));
      pending.cy=Math.max(0f,Math.min(1f,pending.cy));
    }
  }

  static class Pad extends View{
    final Path path=new Path(); final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    boolean ink=false;
    Pad(Context c){ super(c); setBackgroundColor(0xFFF7F3E8);
      paint.setColor(0xFF1A237E); paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(5f); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
    }
    boolean hasInk(){ return ink; }
    void clear(){ path.reset(); ink=false; invalidate(); }
    @Override protected void onDraw(Canvas c){ super.onDraw(c);
      Paint hint=new Paint(Paint.ANTI_ALIAS_FLAG); hint.setColor(0xFF999999); hint.setTextSize(36f);
      if(!ink)c.drawText("Signez ici au doigt",40,getHeight()/2f,hint);
      c.drawPath(path,paint);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
      switch(e.getActionMasked()){
        case MotionEvent.ACTION_DOWN:
          // Figer le défilement : le ScrollView parent ne doit pas intercepter
          // le geste pendant tout le tracé (sinon l'écran bouge en signant).
          if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
          path.moveTo(e.getX(),e.getY()); ink=true; break;
        case MotionEvent.ACTION_MOVE:
          for(int i=0;i<e.getHistorySize();i++)path.lineTo(e.getHistoricalX(i),e.getHistoricalY(i));
          path.lineTo(e.getX(),e.getY()); break;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
          break;
        default: break;
      }
      invalidate(); return true;
    }
    Bitmap bitmap(){
      Bitmap b=Bitmap.createBitmap(Math.max(1,getWidth()),Math.max(1,getHeight()),Bitmap.Config.ARGB_8888);
      Canvas c=new Canvas(b); c.drawColor(Color.TRANSPARENT); c.drawPath(path,paint); return b;
    }
  }
}
