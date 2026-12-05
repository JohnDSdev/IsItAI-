package dev.johnds.isitai;

import android.content.Context;
import java.io.*;
import java.net.URL;
import java.security.MessageDigest;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;

final class ModelStore {
    enum Model {
        SMALL("150M","151 MB","nakas/gpttrace-ettin150-text-v5e/resolve/9dadc95474b74a7be285866203788a6568b3c216","model_quantized.onnx",
            new Download("model_quantized.onnx",151355980L,"7614677d23d9f15595fe0b1a0a824260039a78bf05a62400fdde1724150f5ec9")),
        LARGE("1B","951 MB","nakas/gpttrace-v8s-1b/resolve/ac748e32ca8c90bb8858fadc427757728e27b063","model.onnx",
            new Download("model.onnx",658323L,"10e691b9c6c5d177d98ee12f7e68407f127835227cde8877fd4ac0dd6cff5e33"),
            new Download("model.onnx.data",949946368L,"06813ba022542831a737faeeb141cafa5c53ca631c55a62331c074c8b9e8e85a"));

        final String label,size,repo,modelFile;
        final Download[] files;
        final long bytes;
        Model(String label,String size,String repo,String modelFile, Download... files){
            this.label=label;this.size=size;this.repo=repo;this.modelFile=modelFile;this.files=files;
            long n=0;for(Download f:files)n+=f.bytes;bytes=n;
        }
    }
    private static final class Download {
        final String name,sha;
        final long bytes;
        Download(String name,long bytes,String sha){this.name=name;this.bytes=bytes;this.sha=sha;}
    }

    interface Progress { void update(int percent); }
    private final File root;
    ModelStore(Context context){root=new File(context.getFilesDir(),"models");}
    private File folder(Model model){return new File(root,model.name());}
    File file(Model model){return new File(folder(model),model.modelFile);}
    boolean has(Model model){
        File dir=folder(model);
        if(!new File(dir,"verified").isFile())return false;
        for(Download x:model.files)if(new File(dir,x.name).length()!=x.bytes)return false;
        return true;
    }
    void remove(Model model) throws IOException {
        File dir=folder(model);
        String[] files=dir.list();
        if(files==null)return;
        File marker=new File(dir,"verified");
        if(marker.exists()&&!marker.delete())throw new IOException("Could not remove model.");
        for(String name:files){
            File f=new File(dir,name);
            if(f.exists()&&!f.delete())throw new IOException("Could not remove model.");
        }
    }
    void download(Model m,AtomicBoolean cancelled,Progress progress) throws Exception {
        File dir=folder(m);
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Couldn't create model directory.");
        remove(m);
        if(dir.getUsableSpace()<m.bytes+16L*1024*1024)throw new IOException("Not enough storage.");
        long total=0;
        try {
            for(Download x:m.files){
                if(cancelled.get())throw new CancellationException();
                File partial=new File(dir,x.name+".part");
                HttpsURLConnection http=(HttpsURLConnection)new URL("https://huggingface.co/"+m.repo+"/onnx/"+x.name).openConnection();
                http.setConnectTimeout(20000);http.setReadTimeout(20000);
                http.setRequestProperty("Accept-Encoding","identity");
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                long count=0;int last=-1;
                try(InputStream in=new BufferedInputStream(http.getInputStream(),65536);
                    OutputStream out=new BufferedOutputStream(new FileOutputStream(partial),65536)){
                    byte[] buf=new byte[65536];
                    for(int n;(n=in.read(buf))!=-1;){
                        if(cancelled.get())throw new CancellationException();
                        count+=n;
                        if(count>x.bytes)throw new IOException("Model file is larger than expected.");
                        out.write(buf,0,n);hash.update(buf,0,n);
                        int p=(int)((total+count)*100/m.bytes);
                        if(p!=last){last=p;progress.update(p);}
                    }
                }finally{http.disconnect();}
                if(count!=x.bytes||!hex(hash.digest()).equals(x.sha))throw new IOException("Model could not be verified.");
                if(!partial.renameTo(new File(dir,x.name)))throw new IOException("Couldn't save model.");
                total+=count;
            }
            if(cancelled.get())throw new CancellationException();
            if(!new File(dir,"verified").createNewFile())throw new IOException("Couldn't save model.");
        }catch(Exception e){
            try{remove(m);}catch(IOException ignored){}
            throw e;
        }
    }
    private static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder(bytes.length*2);
        String chars="0123456789abcdef";
        for(byte b:bytes){s.append(chars.charAt((b&255)>>4));s.append(chars.charAt(b&15));}
        return s.toString();
    }
}
