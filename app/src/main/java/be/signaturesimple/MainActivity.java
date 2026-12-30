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
  Spinner spinner; TextView docLabel, histView, status;
  EditText newPerson, blankText;
  Pad pad;
  byte[] docBytes; String docName="document", docMime="";
  File lastPdf;

  int dp(int v){ return Math.round(v*getResources().getDisplayMetrics().density); }

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    prefs=getSharedPreferences("sig",MODE_PRIVATE);
    persons=SignCore.decodeList(prefs.getString("persons",""));
    history=SignCore.decodeList(prefs.getString("history",""));

    ScrollView scroll=new ScrollView(this);
    LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(16),dp(16),dp(16),dp(24));
    scroll.addView(root);

    TextView title=tv("Signature simple",26,true); root.addView(title);
    TextView warn=tv("Signature électronique SIMPLE uniquement — pas une signature qualifiée itsme/eID, valeur juridique plus faible. Chacun signe pour lui-même : ne signez jamais à la place d'autrui. Tout reste sur ce téléphone, aucun envoi.",14,false);
    warn.setTextColor(0xFF8D6E00); root.addView(warn);

    root.addView(tv("1. Document",19,true));
    docLabel=tv("Aucun document choisi",15,false); root.addView(docLabel);
    root.addView(btn("Choisir un PDF ou une image",v->pick()));
    blankText=new EditText(this); blankText.setHint("…ou texte d'un document vierge");
    blankText.setMinLines(3); blankText.setGravity(Gravity.TOP);
    root.addView(blankText);
    root.addView(btn("Utiliser ce texte comme document",v->{
      if(blankText.getText().toString().trim().isEmpty()){ toast("Écrivez d'abord un texte"); return; }
      docBytes=null; docMime="text/plain"; docName="document-texte";
      docLabel.setText("Document : texte saisi ("+blankText.getText().length()+" caractères)");
    }));

    root.addView(tv("2. Signataire",19,true));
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

    root.addView(tv("4. Signer et exporter",19,true));
    status=tv("",15,false); root.addView(status);
    root.addView(btn("Signer → créer le PDF",v->sign()));
    root.addView(btn("Partager le dernier PDF signé",v->share()));

    root.addView(tv("Historique local",19,true));
    histView=tv("",14,false); root.addView(histView);
    refreshPersons(null); refreshHistory();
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
    new Thread(()->{
      try{
        ByteArrayOutputStream bos=new ByteArrayOutputStream();
        try(InputStream in=getContentResolver().openInputStream(uri)){
          byte[] buf=new byte[8192]; int n; while((n=in.read(buf))>0)bos.write(buf,0,n);
        }
        String name=queryName(uri); String mime=getContentResolver().getType(uri);
        runOnUiThread(()->{ docBytes=bos.toByteArray(); docName=name;
          docMime=mime==null?"":mime;
          docLabel.setText("Document : "+name+" ("+Math.max(1,docBytes.length/1024)+" Ko)");
        });
      }catch(Exception e){ runOnUiThread(()->toast("Lecture impossible : "+e.getMessage())); }
    }).start();
  }
  String queryName(Uri uri){
    try(Cursor c=getContentResolver().query(uri,null,null,null,null)){
      if(c!=null&&c.moveToFirst()){ int i=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
        if(i>=0&&c.getString(i)!=null)return c.getString(i); }
    }catch(Exception ignored){}
    return "document";
  }

  void sign(){
    boolean hasDoc=docBytes!=null||"text/plain".equals(docMime);
    if(!SignCore.canSign(hasDoc,signer(),pad.hasInk())){
      toast(!hasDoc?"Choisissez d'abord un document":
        !SignCore.validName(signer())?"Ajoutez/sélectionnez le signataire":"Dessinez la signature");
      return;
    }
    status.setText("Création du PDF…");
    Bitmap sig=pad.bitmap(); String who=signer();
    new Thread(()->{
      try{
        File out=buildPdf(who,sig);
        long now=System.currentTimeMillis();
        history=SignCore.addHistory(history,SignCore.historyLine(docName,who,now),100);
        runOnUiThread(()->{ lastPdf=out; save(); refreshHistory();
          status.setText("PDF signé créé : "+out.getName()+"\nSignature simple, pas qualifiée itsme/eID.");
          share();
        });
      }catch(Exception e){ runOnUiThread(()->status.setText("Échec : "+e.getMessage())); }
    }).start();
  }

  File buildPdf(String who,Bitmap sig) throws Exception {
    PdfDocument doc=new PdfDocument();
    List<Bitmap> pages=new ArrayList<>(); List<int[]> sizes=new ArrayList<>();
    if("text/plain".equals(docMime)){
      sizes.add(new int[]{595,842});
    } else if(docMime.startsWith("image/")){
      Bitmap img=BitmapFactory.decodeByteArray(docBytes,0,docBytes.length);
      if(img==null)throw new IOException("Image illisible");
      pages.add(img); sizes.add(new int[]{595,Math.max(300,595*img.getHeight()/Math.max(1,img.getWidth()))});
    } else {
      // PDF : chaque page rendue en image (texte non sélectionnable dans le résultat)
      File tmp=new File(getCacheDir(),"in.pdf");
      try(FileOutputStream o=new FileOutputStream(tmp)){ o.write(docBytes); }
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
    String when=new SimpleDateFormat("dd/MM/yyyy 'à' HH:mm",Locale.FRANCE).format(new Date());
    for(int i=0;i<sizes.size();i++){
      int pw=sizes.get(i)[0], ph=sizes.get(i)[1];
      PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(pw,ph,i+1).create());
      Canvas c=page.getCanvas(); c.drawColor(Color.WHITE);
      if("text/plain".equals(docMime)){
        Paint tp=new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(Color.BLACK); tp.setTextSize(13);
        drawWrapped(c,blankText.getText().toString(),tp,42,64,pw-84,ph-220);
      } else {
        Bitmap bmp=pages.get(i);
        c.drawBitmap(bmp,null,new RectF(0,0,pw,ph),new Paint(Paint.FILTER_BITMAP_FLAG));
      }
      if(i==sizes.size()-1){
        float[] pl=SignCore.placement(pw,ph);
        Paint box=new Paint(); box.setColor(0xFFF7F3E8);
        c.drawRect(pl[0]-8,pl[1]-8,pl[0]+pl[2]+8,pl[1]+pl[3]+58,box);
        c.drawBitmap(sig,null,new RectF(pl[0],pl[1],pl[0]+pl[2],pl[1]+pl[3]),
          new Paint(Paint.FILTER_BITMAP_FLAG));
        Paint tp=new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(Color.BLACK); tp.setTextSize(11);
        c.drawText(who+" — "+when,pl[0],pl[1]+pl[3]+18,tp);
        tp.setTextSize(9); tp.setColor(0xFF555555);
        c.drawText("Signé électroniquement (signature simple)",pl[0],pl[1]+pl[3]+34,tp);
        c.drawText("Pas une signature qualifiée itsme/eID",pl[0],pl[1]+pl[3]+48,tp);
      }
      doc.finishPage(page);
    }
    File dir=new File(getExternalFilesDir(null),"signes"); dir.mkdirs();
    String base=SignCore.safeFileName(docName.replaceAll("\\.[^.]+$",""));
    File out=new File(dir,base+"-signe.pdf");
    try(FileOutputStream o=new FileOutputStream(out)){ doc.writeTo(o); }
    doc.close();
    return out;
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
