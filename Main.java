package vn.nghi.phonemanager;
import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.telephony.*;
import android.provider.*;
import android.Manifest.permission;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

public class Main extends Activity {
 LinearLayout page;
 EditText host,key,to,body;
 Spinner mode,device;
 CheckBox[] checks=new CheckBox[4];
 String[] perms={permission.READ_PHONE_STATE,permission.READ_CONTACTS,permission.READ_SMS,permission.READ_CALL_LOG};
 String[] names={"Hai SIM","Danh bạ","SMS","Nhật ký cuộc gọi"};
 TextView status,info,draft;
 Button start,send,open;
 Handler timer=new Handler(Looper.getMainLooper());
 ExecutorService worker=Executors.newSingleThreadExecutor();
 volatile Session current;
 JSONObject pending;
 <T extends View> T add(T v){page.addView(v,-1,-2);return v;}
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 TextView label(String s,int size){
  TextView t=add(new TextView(this));t.setText(s);t.setTextSize(size);
  t.setTextColor(0xff103548);t.setPadding(0,dp(9),0,dp(7));return t;
 }
 EditText field(String s){EditText e=add(new EditText(this));e.setHint(s);e.setSingleLine();return e;}
 Spinner select(String... items){Spinner v=add(new Spinner(this));v.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,items));return v;}
 Button button(String s,Runnable r){Button b=add(new Button(this));b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->r.run());return b;}
 void note(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 public void onCreate(Bundle b){
  super.onCreate(b);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff1f7fa);
  page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);page.setPadding(dp(20),dp(40),dp(20),dp(50));
  scroll.addView(page);setContentView(scroll);
  label("Phone Manager",30);
  label("THIẾT BỊ NÀY",13);
  device=select("A  ·  Redmi","B  ·  POCO");
  mode=select("Client  ·  Xem máy kia","Server  ·  Chia sẻ","Hybrid  ·  Hai chiều");
  host=field("https://sim.example.com");
  key=field("Khóa ghép đôi 64 ký tự hex");key.setInputType(129);
  label("CHIA SẺ TỪ MÁY NÀY",13);
  label("Chỉ khi mở app. Máy ghép đôi có thể đọc nội dung đã chọn, kể cả mã xác thực trong SMS. Mỗi mục tối đa 100 dòng.",15);
  for(int i=0;i<4;i++){checks[i]=add(new CheckBox(this));checks[i].setText(names[i]);}
  start=button("Bắt đầu phiên",()->{if(current!=null)stop();else begin();});
  status=label("Chưa kết nối",16);
  label("TIN NHẮN",13);
  to=field("Số người nhận");to.setInputType(3);
  body=field("Nội dung SMS");body.setSingleLine(false);body.setMaxLines(5);
  button("Gửi qua app SMS máy này",()->compose(to.getText().toString(),body.getText().toString()));
  send=button("Chuyển bản nháp sang máy kia",()->sendDraft());
  draft=label("",16);
  open=button("Duyệt trong app SMS máy này",()->{
   if(pending!=null)compose(pending.optString("to"),pending.optString("body"));
  });
  label("DỮ LIỆU MÁY KIA",13);
  info=label("",17);reset();
 }
 void compose(String tel,String msg){
  if(!tel.matches("[+]?[0-9]{3,15}")||msg.trim().isEmpty()){note("Kiểm tra số và nội dung");return;}
  try{startActivity(new Intent(Intent.ACTION_SENDTO,Uri.parse("smsto:"+tel)).putExtra("sms_body",msg));}
  catch(Exception e){note("Không mở được ứng dụng SMS");}
 }
 void reset(){pending=null;open.setVisibility(8);draft.setText("");info.setText("");send.setEnabled(false);}
 void controls(boolean enabled){
  for(View v:new View[]{host,key,mode,device})v.setEnabled(enabled);
  for(View v:checks)v.setEnabled(enabled);
  start.setText(enabled?"Bắt đầu phiên":"Dừng phiên");
 }
 void begin(){
  try{
   String url=host.getText().toString().trim().replaceAll("/+$","");
   String code=key.getText().toString().trim();
   if(!url.matches("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?")||!code.matches("[0-9a-f]{64}")){note("Cần địa chỉ HTTPS và khóa hex chữ thường 64 ký tự");return;}
   int m=mode.getSelectedItemPosition();
   boolean[] flags=new boolean[4];
   ArrayList<String> ask=new ArrayList<>();
   for(int i=0;i<4;i++)if(flags[i]=m!=0&&checks[i].isChecked()){
    if(checkSelfPermission(perms[i])!=0)ask.add(perms[i]);
   }
   if(!ask.isEmpty()){requestPermissions(ask.toArray(new String[0]),7);note("Sau khi cấp quyền, bấm bắt đầu lại. Bỏ chọn mục bị từ chối.");return;}
   current=new Session(url,code,device.getSelectedItemPosition()==0,m,flags);
   controls(false);send.setEnabled(m!=1);status.setText("Đang kết nối…");poll(current);
  }catch(Exception e){note("Kiểm tra cấu hình");}
 }
 void stop(){
  Session s=current;current=null;timer.removeCallbacksAndMessages(null);controls(true);reset();status.setText("Đã dừng");
  if(s!=null&&s.share)worker.execute(()->{try{s.request(s.me,"DELETE",null);}catch(Exception ignored){}});
 }
 protected void onStop(){super.onStop();stop();}
 protected void onDestroy(){worker.shutdown();super.onDestroy();}
 static class Session {
  final String base,me,other,token;
  final boolean share,read;
  final boolean[] flags;
  final SecretKeySpec aes;
  Session(String url,String secret,boolean a,int m,boolean[] f)throws Exception{
   base=url;me=a?"/A":"/B";other=a?"/B":"/A";share=m!=0;read=m!=1;flags=f;
   MessageDigest hash=MessageDigest.getInstance("SHA-256");
   aes=new SecretKeySpec(hash.digest(("data:"+secret).getBytes("UTF-8")),"AES");
   StringBuilder hex=new StringBuilder();
   for(byte b:hash.digest(("auth:"+secret).getBytes("UTF-8")))hex.append(String.format(Locale.US,"%02x",b&255));
   token=hex.toString();
  }
  JSONObject request(String path,String method,JSONObject object)throws Exception{
   HttpsURLConnection c=(HttpsURLConnection)new URL(base+path).openConnection();
   try{
    c.setInstanceFollowRedirects(false);c.setConnectTimeout(6000);c.setReadTimeout(7000);
    c.setRequestMethod(method);c.setUseCaches(false);c.setRequestProperty("Authorization","Bearer "+token);
    Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
    if(object!=null){
     object.put("time",System.currentTimeMillis());
     cipher.init(Cipher.ENCRYPT_MODE,aes);cipher.updateAAD(path.getBytes("UTF-8"));
     byte[] payload=cipher.doFinal(object.toString().getBytes("UTF-8"));
     c.setDoOutput(true);c.setFixedLengthStreamingMode(12+payload.length);
     c.setRequestProperty("Content-Type","application/octet-stream");
     try(OutputStream out=c.getOutputStream()){out.write(cipher.getIV());out.write(payload);}
    }
    int code=c.getResponseCode();
    if(code==204)return null;
    if(code!=200||!method.equals("GET"))throw new IOException("HTTP "+code);
    ByteArrayOutputStream data=new ByteArrayOutputStream();
    try(InputStream in=c.getInputStream()){
     byte[] buf=new byte[4096];int n;
     while((n=in.read(buf))!=-1){if(data.size()+n>1048576)throw new IOException();data.write(buf,0,n);}
    }
    byte[] raw=data.toByteArray();
    cipher.init(Cipher.DECRYPT_MODE,aes,new GCMParameterSpec(128,raw,0,12));
    cipher.updateAAD(path.getBytes("UTF-8"));
    JSONObject result=new JSONObject(new String(cipher.doFinal(raw,12,raw.length-12),"UTF-8"));
    if(Math.abs(System.currentTimeMillis()-result.getLong("time"))>45000)return null;
    return result;
   }finally{c.disconnect();}
  }
 }
 void sendDraft(){
  Session s=current;if(s==null||!s.read)return;
  String tel=to.getText().toString(),msg=body.getText().toString();
  if(!tel.matches("[+]?[0-9]{3,15}")||msg.trim().isEmpty()||msg.length()>1600){note("Kiểm tra số và nội dung (tối đa 1600 ký tự)");return;}
  worker.execute(()->{
   if(current!=s)return;
   try{s.request("/draft"+s.other.substring(1),"POST",new JSONObject().put("to",tel).put("body",msg));
    timer.post(()->{if(current==s)note("Đã chuyển lên VPS trong 45 giây. Cần xác nhận ở máy kia.");});
   }catch(Exception e){timer.post(()->note("Không chuyển được bản nháp"));}
  });
 }
 static String date(long time){return new java.text.SimpleDateFormat("dd/MM HH:mm:ss",Locale.US).format(new Date(time));}
 String snapshot(Session s){
  StringBuilder out=new StringBuilder();
  for(int i=0;i<4;i++)if(s.flags[i]){
   out.append(names[i]).append("\n");
   try{
    if(i==0){
     String[] slots={"Không thấy SIM hoạt động","Không thấy SIM hoạt động"};
     List<SubscriptionInfo> list=getSystemService(SubscriptionManager.class).getActiveSubscriptionInfoList();
     if(list!=null)for(SubscriptionInfo sub:list){
      int k=sub.getSimSlotIndex();
      if(k>=0&&k<2)slots[k]=sub.getCarrierName()+" · Đang bật";
     }
     for(int k=0;k<2;k++)out.append("SIM "+(k+1)+"   "+slots[k]+"\n");
    }else{
     Uri uri=i==1?ContactsContract.CommonDataKinds.Phone.CONTENT_URI:i==2?Telephony.Sms.CONTENT_URI:CallLog.Calls.CONTENT_URI;
     String[] cols=i==1?new String[]{"display_name","data1"}:i==2?new String[]{"date","address","type","body"}:new String[]{"date","number","type","duration"};
     try(Cursor c=getContentResolver().query(uri,cols,null,null,i==1?"display_name ASC":"date DESC")){
      if(c==null)throw new IOException();
      if(c.getCount()==0)out.append("Chưa có dữ liệu\n");
      for(int j=0;j<100&&c.moveToNext();j++){
       if(i==1)out.append(c.getString(0)+" · "+c.getString(1)+"\n");
       else{
        int type=c.getInt(2);
        String direction=type==1?"Đến":type==2?"Đi":i==3&&type==3?"Nhỡ":"Khác";
        String content=String.valueOf(c.getString(3));
        if(content.length()>1200)content=content.substring(0,1200)+"…";
        out.append(date(c.getLong(0))+" · "+direction+"\n"+c.getString(1)+" · "+content+(i==3?" giây":"")+"\n\n");
       }
      }
     }
    }
   }catch(Exception e){out.append("Không đọc được. Kiểm tra quyền trên máy chia sẻ.\n");}
   out.append("\n");
  }
  return out.length()==0?"Chưa chọn dữ liệu chia sẻ":out.toString();
 }
 void poll(Session s){
  if(current!=s)return;
  worker.execute(()->{
   try{
    if(current!=s)return;
    if(s.share){
     String text=snapshot(s);if(current!=s)return;
     s.request(s.me,"POST",new JSONObject().put("text",text));
    }
    JSONObject remote=s.read?s.request(s.other,"GET",null):null;
    JSONObject d=s.share?s.request("/draft"+s.me.substring(1),"GET",null):null;
    timer.post(()->{
     if(current!=s)return;
     status.setText((s.share?"Đang chia sẻ · ":"")+"VPS kết nối lúc "+date(System.currentTimeMillis()));
     info.setText(!s.read?"Chế độ Server":remote==null?"Chờ máy kia hoặc dữ liệu đã hết hạn":"Cập nhật "+date(remote.optLong("time"))+"\n\n"+remote.optString("text"));
     pending=d;open.setVisibility(d==null?8:0);
     draft.setText(d==null?"":"Bản nháp từ máy kia\n"+d.optString("to")+"\n"+d.optString("body"));
    });
   }catch(Exception e){timer.post(()->{if(current==s){reset();send.setEnabled(s.read);status.setText("Lỗi kết nối. Kiểm tra HTTPS, khóa và giờ hai máy. Đang thử lại…");}});}
   timer.postDelayed(()->poll(s),12000);
  });
 }
}
