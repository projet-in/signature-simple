package be.signaturesimple;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
public class FileShareProvider extends ContentProvider{
  public boolean onCreate(){ return true; }
  File file(Uri u){ return new File(new File(getContext().getExternalFilesDir(null),"signes"),
      new File(u.getLastPathSegment()).getName()); }
  public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
    return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);
  }
  public String getType(Uri u){ return "application/pdf"; }
  public Cursor query(Uri u,String[] p,String s,String[] a,String o){ return null; }
  public Uri insert(Uri u,ContentValues v){ return null; }
  public int delete(Uri u,String s,String[] a){ return 0; }
  public int update(Uri u,ContentValues v,String s,String[] a){ return 0; }
}
