package tw.rainbow.zhuyin;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.UUID;

public final class GifShareProvider extends ContentProvider {
    static File directory(Context c){return new File(c.getCacheDir(),"gifshare");}
    static File save(Context c,byte[] data)throws IOException{
        File root=directory(c);if(!root.isDirectory()&&!root.mkdirs())throw new IOException("無法建立 GIF 暫存");
        File[] old=root.listFiles();if(old!=null)for(File f:old)if(System.currentTimeMillis()-f.lastModified()>24L*60*60*1000)f.delete();
        File out=new File(root,UUID.randomUUID().toString()+".gif");try(FileOutputStream stream=new FileOutputStream(out)){stream.write(data);}catch(IOException e){out.delete();throw e;}return out;
    }
    @Override public boolean onCreate(){return true;}
    private File file(Uri uri)throws FileNotFoundException{
        if(uri.getPathSegments().size()!=1)throw new FileNotFoundException();
        String name=uri.getLastPathSegment();if(name==null||!name.matches("[0-9a-fA-F-]{36}\\.gif"))throw new FileNotFoundException();
        File f=new File(directory(getContext()),name);if(!f.isFile())throw new FileNotFoundException();return f;
    }
    @Override public String getType(Uri uri){return "image/gif";}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{if(!"r".equals(mode))throw new FileNotFoundException();return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY);}
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        try{File f=file(uri);String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;MatrixCursor result=new MatrixCursor(cols);Object[] values=new Object[cols.length];for(int i=0;i<cols.length;i++)if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))values[i]=f.getName();else if(OpenableColumns.SIZE.equals(cols[i]))values[i]=f.length();result.addRow(values);return result;}catch(FileNotFoundException e){return null;}
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
}
