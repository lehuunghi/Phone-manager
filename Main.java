package vn.nghi.phonemanager;
import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.content.*;
import android.database.Cursor;
import android.net.*;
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
 SharedPreferences prefs;
 String savedKey="",savedUrl="";
 CheckBox background,allow;
 String grant="";
 TextView access;
 static final String ALIAS="phone-manager-v2";
 SecretKey storageKey()throws Exception{
  KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
  if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
  KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
  gen.init(new android.security.keystore.KeyGenParameterSpec.Builder(ALIAS,3)
    .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());
  return gen.generateKey();
 }
 void remember(String url,String secret)throws Exception{
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,storageKey());
  c.updateAAD(url.getBytes("UTF-8"));
  byte[] ciphertext=c.doFinal(secret.getBytes("UTF-8"));
  prefs.edit().putString("url",url).putString("iv",Base64.getEncoder().encodeToString(c.getIV()))
    .putString("data",Base64.getEncoder().encodeToString(ciphertext)).apply();
  savedKey=secret;savedUrl=url;key.setText("");key.setHint("Đã ghép đôi");
 }
 void loadKey(){
  prefs=getSharedPreferences("phone",0);
  try{
   String u=prefs.getString("url","");
   if(u.isEmpty())return;
   Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
   c.init(Cipher.DECRYPT_MODE,storageKey(),new GCMParameterSpec(128,Base64.getDecoder().decode(prefs.getString("iv",""))));
   c.updateAAD(u.getBytes("UTF-8"));
   savedKey=new String(c.doFinal(Base64.getDecoder().decode(prefs.getString("data",""))),"UTF-8");
   savedUrl=u;host.setText(u);key.setHint("Đã ghép đôi");
   device.setSelection(prefs.getInt("device",0));mode.setSelection(prefs.getInt("mode",0));
  }catch(Exception e){note("Cần ghép đôi lại");}
 }
 void pair(){
  if(current!=null){note("Dừng phiên trước khi ghép đôi");return;}
  String u=host.getText().toString().trim().replaceAll("/+$",""),pin=key.getText().toString();
  if(!u.matches("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?")||!pin.matches("[0-9]{6}")){note("Nhập HTTPS và mã 6 số từ VPS");return;}
  worker.execute(()->{
   try{
    HttpsURLConnection c=(HttpsURLConnection)new URL(u+"/pair").openConnection();
    byte[] raw=new byte[64];
    try{
     c.setInstanceFollowRedirects(false);c.setConnectTimeout(6000);c.setReadTimeout(7000);
     c.setDoOutput(true);c.setFixedLengthStreamingMode(6);c.setRequestMethod("POST");
     c.setRequestProperty("Content-Type","application/octet-stream");
     try(OutputStream o=c.getOutputStream()){o.write(pin.getBytes("UTF-8"));}
     if(c.getResponseCode()!=200)throw new IOException();
     try(DataInputStream in=new DataInputStream(c.getInputStream())){in.readFully(raw);}
    }finally{c.disconnect();}
    String secret=new String(raw,"UTF-8");
    if(!secret.matches("[a-f0-9]{64}"))throw new IOException();
    runOnUiThread(()->{
     if(!unlocked||current!=null||isDestroyed()||!pin.equals(key.getText().toString()))return;
     try{remember(u,secret);host.setText(u);note("Đã lưu ghép đôi");}catch(Exception e){note("Lỗi lưu khóa");}
    });
   }catch(Exception e){runOnUiThread(()->note("Ghép đôi lỗi. Kiểm tra URL, mã hoặc tạo mã mới."));}
  });
 }
 static volatile String received="",submitted="";
 static JSONObject report(Session s,String text)throws Exception{
  return new JSONObject().put("text",text).put("grant",s.grant).put("received",received).put("submitted",submitted);
 }
 String outgoing="";
 TextView progress;
 AlertDialog popup;
 boolean unlocked,authPending;
 void direct(String tel,String msg){direct(tel,msg,"");}
 void direct(String tel,String msg,String id){
  if(!tel.matches("[+]?[0-9]{3,15}")||msg.trim().isEmpty()||msg.length()>1600){note("Kiểm tra số và nội dung (1–1600 ký tự)");return;}
  if(checkSelfPermission(permission.SEND_SMS)!=0||checkSelfPermission(permission.READ_PHONE_STATE)!=0){
   requestPermissions(new String[]{permission.SEND_SMS,permission.READ_PHONE_STATE},9);
   note("Sau khi cấp quyền, bấm lại. Nếu bị chặn hãy dùng app SMS.");return;
  }
  try{
   List<SubscriptionInfo> list=getSystemService(SubscriptionManager.class).getActiveSubscriptionInfoList();
   if(list==null||list.isEmpty()){note("Không có SIM hoạt động");return;}
   String[] labels=new String[list.size()];
   for(int j=0;j<labels.length;j++){
    SubscriptionInfo sub=list.get(j);
    labels[j]="SIM "+(sub.getSimSlotIndex()+1)+" · "+sub.getCarrierName();
   }
   popup=new AlertDialog.Builder(this).setTitle("Chọn SIM trên máy này").setItems(labels,(dialog,i)->{
    int subId=list.get(i).getSubscriptionId();
    SmsManager sms=Build.VERSION.SDK_INT>=31?getSystemService(SmsManager.class).createForSubscriptionId(subId):SmsManager.getSmsManagerForSubscriptionId(subId);
    ArrayList<String> parts=sms.divideMessage(msg);
    popup=new AlertDialog.Builder(this).setTitle("Gửi tới "+tel+"?").setMessage(labels[i]+" · "+parts.size()+" phần, có thể mất phí\n\n"+msg)
     .setNegativeButton("Hủy",null).setPositiveButton("Gửi SMS",(d,w)->{
      try{
       if(!unlocked)return;
       if(!id.isEmpty()&&(pending==null||!id.equals(pending.optString("id"))||id.equals(submitted)||Math.abs(System.currentTimeMillis()-pending.optLong("time"))>45000)){
        note("Yêu cầu đã xử lý, thay đổi hoặc hết hạn");return;
       }
       if(parts.size()==1)sms.sendTextMessage(tel,null,msg,null,null);
       else sms.sendMultipartTextMessage(tel,null,parts,null,null);
       if(!id.isEmpty()){submitted=id;open.setVisibility(8);fallback.setVisibility(8);draft.setText("Đã chuyển yêu cầu cho Android");}
       note("Đã yêu cầu gửi, chưa xác nhận phát thành công");
      }catch(Exception e){note("Không gửi được. Kiểm tra SIM và quyền SMS.");}
     }).show();
   }).show();
  }catch(Exception e){note("Không lấy được SIM");}
 }
 static String sims(Context ctx){
  String[] slots={"Không thấy SIM hoạt động","Không thấy SIM hoạt động"};
  List<SubscriptionInfo> list=ctx.getSystemService(SubscriptionManager.class).getActiveSubscriptionInfoList();
  if(list!=null)for(SubscriptionInfo sub:list){
   int k=sub.getSimSlotIndex();
   if(k>=0&&k<2)slots[k]=sub.getCarrierName()+" · Đang bật";
  }
  return "SIM 1   "+slots[0]+"\nSIM 2   "+slots[1]+"\n";
 }
 static class Retry {
  int failures;
  int fail(){int delay=Math.min(30,2<<failures);failures=Math.min(4,failures+1);return delay;}
  void reset(){failures=0;}
 }
 static String problem(Exception error){
  if(error instanceof SecurityException)return "Kiểm tra quyền điện thoại";
  if(error instanceof javax.net.ssl.SSLException)return "Kiểm tra HTTPS và giờ hệ thống";
  if(error instanceof GeneralSecurityException||"HTTP 403".equals(error.getMessage())||"HTTP 401".equals(error.getMessage()))return "Kiểm tra khóa ghép đôi";
  if(error instanceof UnknownHostException||error instanceof NoRouteToHostException)return "Chưa có mạng hoặc lỗi DNS";
  return "Chưa kết nối được VPS";
 }
 public static class Sync extends Service {
  static volatile Session active;
  static volatile boolean visible;
  ScheduledExecutorService jobs=Executors.newSingleThreadScheduledExecutor();
  Session owner;
  Notification notification(String text){
   NotificationManager nm=getSystemService(NotificationManager.class);
   nm.createNotificationChannel(new NotificationChannel("sync","Đồng bộ SIM",NotificationManager.IMPORTANCE_LOW));
   PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Sync.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
   PendingIntent show=PendingIntent.getActivity(this,2,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
   return new Notification.Builder(this,"sync").setSmallIcon(android.R.drawable.stat_notify_sync)
    .setContentTitle("Phone Manager · Chia sẻ SIM").setContentText(text).setOngoing(true)
    .setContentIntent(show).addAction(android.R.drawable.ic_delete,"Dừng",stop).build();
  }
  public IBinder onBind(Intent i){return null;}
  public int onStartCommand(Intent intent,int flags,int id){
   if(intent==null||"stop".equals(intent.getAction())||active==null){active=null;stopSelf();return START_NOT_STICKY;}
   startForeground(41,notification("Đang chia sẻ trạng thái SIM"));
   if(owner==null){
    try{getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(changes);}
    catch(RuntimeException ignored){}
   }
   owner=active;wake();return START_NOT_STICKY;
  }
  final Retry retry=new Retry();
  ScheduledFuture<?> next;
  final ConnectivityManager.NetworkCallback changes=new ConnectivityManager.NetworkCallback(){
   public void onAvailable(Network network){wake();}
  };
  void wake(){
   try{jobs.execute(()->{retry.reset();schedule(0);});}
   catch(RejectedExecutionException ignored){}
  }
  void schedule(int seconds){
   if(next!=null)next.cancel(false);
   if(!jobs.isShutdown())next=jobs.schedule(this::tick,seconds,TimeUnit.SECONDS);
  }
  void tick(){
   int delay=12;
   Session s=active;
   try{
    if(s==null||visible)return;
    String txt=sims(this);
    if(active!=s||visible)return;
    s.request(s.me,"POST",report(s,txt));
    if(active!=s||visible)return;
    JSONObject draft=s.approvedDraft();
    retry.reset();
    update(s,draft==null?"Đã đồng bộ SIM · "+date(System.currentTimeMillis()):"Có bản nháp SMS · Chạm để duyệt");
   }catch(Exception error){
    delay=retry.fail();
    update(s,problem(error)+" · Thử lại sau "+delay+" giây");
   }finally{schedule(delay);}
  }
  void update(Session s,String text){
   if(active==s&&!visible)getSystemService(NotificationManager.class).notify(41,notification(text));
  }
  public void onTimeout(int startId,int type){active=null;stopSelf();}
  public void onDestroy(){
   try{getSystemService(ConnectivityManager.class).unregisterNetworkCallback(changes);}catch(RuntimeException ignored){}
   if(active==owner)active=null;jobs.shutdownNow();super.onDestroy();}
 }
 void endSync(){Sync.active=null;stopService(new Intent(this,Sync.class));}
 void resumeSession(){
  Sync.visible=true;
  Session s=Sync.active;
  if(s==null&&current==null)status.setText("Chưa kết nối");
  if(s!=null&&current==null){
   allow.setChecked(!s.grant.isEmpty());background.setChecked(true);checks[0].setChecked(true);current=s;controls(false);send.setEnabled(false);status.setText("Đang tiếp tục phiên SIM");poll(s);
  }
 }
 LinearLayout page;
 EditText host,key,to,body;
 Spinner mode,device;
 CheckBox[] checks=new CheckBox[4];
 String[] perms={permission.READ_PHONE_STATE,permission.READ_CONTACTS,permission.READ_SMS,permission.READ_CALL_LOG};
 String[] names={"Hai SIM","Danh bạ","SMS","Nhật ký cuộc gọi"};
 TextView status,info,draft;
 Button start,send,open,fallback;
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
 void permissionsPanel(){
  String[] all={permission.READ_PHONE_STATE,permission.READ_CONTACTS,permission.READ_SMS,permission.READ_CALL_LOG,permission.SEND_SMS,permission.POST_NOTIFICATIONS};
  String[] titles={"Xem trạng thái SIM","Đọc danh bạ","Đọc SMS (có thể gồm OTP)","Đọc nhật ký cuộc gọi","Gửi SMS có xác nhận","Thông báo phiên nền"};
  int count=Build.VERSION.SDK_INT>=33?6:5;
  LinearLayout box=new LinearLayout(this);
  box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(20),dp(8),dp(20),dp(8));
  TextView help=new TextView(this);
  help.setText("Chọn tính năng cần dùng trên máy này. Máy chỉ xem dữ liệu từ xa có thể bỏ qua. Cấp quyền không tự bật chia sẻ. Android có thể chặn quyền SMS hoặc nhật ký.");
  box.addView(help);
  CheckBox[] rows=new CheckBox[count];
  for(int i=0;i<count;i++){
   boolean ok=checkSelfPermission(all[i])==0;
   CheckBox row=new CheckBox(this);rows[i]=row;
   row.setText(titles[i]+(ok?" · đã cấp":" · chưa cấp"));
   row.setChecked(ok);row.setEnabled(!ok);box.addView(row);
  }
  ScrollView sc=new ScrollView(this);sc.addView(box);
  popup=new AlertDialog.Builder(this).setTitle("Quyền trên máy này").setView(sc)
   .setNegativeButton("Đóng",null)
   .setNeutralButton("Cài đặt", (d,w)->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))))
   .setPositiveButton("Xin quyền đã chọn",(d,w)->{
    ArrayList<String> missing=new ArrayList<>();
    for(int i=0;i<count;i++)if(rows[i].isEnabled()&&rows[i].isChecked())missing.add(all[i]);
    if(!missing.isEmpty())requestPermissions(missing.toArray(new String[0]),42);
   }).show();
 }
 @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
  super.onRequestPermissionsResult(code,permissions,results);
  if(unlocked&&code==42&&!isFinishing()&&!isDestroyed())permissionsPanel();
 }
 public void onCreate(Bundle b){
  super.onCreate(null);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  gate();
 }
 void gate(){
  unlocked=false;
  if(popup!=null){popup.dismiss();popup=null;}
  page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
  page.setGravity(Gravity.CENTER);page.setPadding(dp(30),dp(40),dp(30),dp(40));
  page.setBackgroundColor(0xfff1f7fa);setContentView(page);
  label("Phone Manager",30);
  label("Ứng dụng đã khóa. Dùng khóa màn hình của điện thoại để tiếp tục.",17);
  button("Mở khóa",()->{
   if(authPending)return;
   KeyguardManager km=getSystemService(KeyguardManager.class);
   Intent auth=km.createConfirmDeviceCredentialIntent("Phone Manager","Xác thực để xem dữ liệu và quản lý SMS");
   if(!km.isDeviceSecure()||auth==null){note("Hãy đặt PIN, mật khẩu hoặc hình mở khóa trong cài đặt Android.");return;}
   try{authPending=true;startActivityForResult(auth,84);}
   catch(Exception e){authPending=false;note("Không thể mở xác thực Android");}
  });
 }
 protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(code!=84||!authPending)return;
  authPending=false;
  if(result==RESULT_OK&&!isFinishing()){unlocked=true;buildPage();resumeSession();}
 }
 void buildPage(){
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff1f7fa);
  page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);page.setPadding(dp(20),dp(40),dp(20),dp(50));
  scroll.addView(page);setContentView(scroll);
  label("Phone Manager",30);
  button("Khóa ngay",this::lockNow);
  label("THIẾT BỊ NÀY",13);
  device=select("A  ·  Redmi","B  ·  POCO");
  mode=select("Client  ·  Xem máy kia","Server  ·  Chia sẻ","Hybrid  ·  Hai chiều");
  host=field("https://sim.example.com");
  key=field("Mã 6 số từ VPS");key.setInputType(18);key.setSaveEnabled(false);loadKey();
  button("Ghép đôi",this::pair);
  button("Kiểm tra và cấp quyền",this::permissionsPanel);
  if(!prefs.getBoolean("intro3",false)){
   prefs.edit().putBoolean("intro3",true).apply();
   permissionsPanel();
  }
  button("Quên máy chủ",()->{endSync();stop();prefs.edit().clear().apply();savedKey="";savedUrl="";host.setText("");key.setText("");key.setHint("Mã 6 số từ VPS");});
  label("CHIA SẺ TỪ MÁY NÀY",13);
  label("Chỉ khi mở app. Máy ghép đôi có thể đọc nội dung đã chọn, kể cả mã xác thực trong SMS. Mỗi mục tối đa 100 dòng.",15);
  for(int i=0;i<4;i++){checks[i]=add(new CheckBox(this));checks[i].setText(names[i]);}
  background=add(new CheckBox(this));background.setText("Chạy nền · Hai SIM và tùy chọn nhận bản nháp (Server/Hybrid)");
  allow=add(new CheckBox(this));allow.setText("Server / Hybrid · Nhận yêu cầu SMS từ máy ghép đôi trong phiên này. Duyệt từng tin trước khi gửi.");
  start=button("Bắt đầu phiên",()->{if(current!=null){endSync();stop();}else begin();});
  status=label("Chưa kết nối",16);
  label("TIN NHẮN",13);
  to=field("Số người nhận");to.setInputType(3);
  body=field("Nội dung SMS");body.setSingleLine(false);body.setMaxLines(5);
  button("Gửi trực tiếp bằng SIM máy này",()->direct(to.getText().toString(),body.getText().toString()));
  button("Gửi qua app SMS máy này",()->compose(to.getText().toString(),body.getText().toString()));
  access=label("",15);
  send=button("Yêu cầu máy kia gửi bằng SIM của máy đó",()->sendDraft());
  progress=label("Cần xác nhận trên máy kia. Yêu cầu có hiệu lực 45 giây.",15);
  draft=label("",16);
  open=button("Duyệt và gửi trực tiếp trên máy này",()->{
   if(pending!=null)direct(pending.optString("to"),pending.optString("body"),pending.optString("id"));
  });
  fallback=button("Mở bản nháp trong ứng dụng SMS",()->{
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
 void reset(){grant="";access.setText("");pending=null;open.setVisibility(8);fallback.setVisibility(8);draft.setText("");info.setText("");send.setEnabled(false);}
 void controls(boolean enabled){
  for(View v:new View[]{host,key,mode,device})v.setEnabled(enabled);
  background.setEnabled(enabled);allow.setEnabled(enabled);
  for(View v:checks)v.setEnabled(enabled);
  start.setText(enabled?"Bắt đầu phiên":"Dừng phiên");
 }
 void begin(){
  try{
   String url=host.getText().toString().trim().replaceAll("/+$","");
   String code=savedKey;
   if(!url.equals(savedUrl)||code.isEmpty()){note("Ghép đôi với VPS trước");return;}
   int m=mode.getSelectedItemPosition();
   if(background.isChecked()){
    if(m==0||!checks[0].isChecked()||checks[1].isChecked()||checks[2].isChecked()||checks[3].isChecked()){
     note("Chế độ nền cần Server hoặc Hybrid, chỉ chọn Hai SIM.");return;
    }
    if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(permission.POST_NOTIFICATIONS)!=0){
     requestPermissions(new String[]{permission.POST_NOTIFICATIONS},8);return;
    }
    if(!getSystemService(NotificationManager.class).areNotificationsEnabled()){note("Bật thông báo để chạy nền");return;}
   }
   boolean[] flags=new boolean[4];
   ArrayList<String> ask=new ArrayList<>();
   for(int i=0;i<4;i++)if(flags[i]=m!=0&&checks[i].isChecked()){
    if(checkSelfPermission(perms[i])!=0)ask.add(perms[i]);
   }
   if(!ask.isEmpty()){requestPermissions(ask.toArray(new String[0]),7);note("Sau khi cấp quyền, bấm bắt đầu lại. Bỏ chọn mục bị từ chối.");return;}
   current=new Session(url,code,device.getSelectedItemPosition()==0,m,flags);
   if(current.share&&allow.isChecked())current.grant=UUID.randomUUID().toString();
   prefs.edit().putInt("device",device.getSelectedItemPosition()).putInt("mode",m).apply();
   if(background.isChecked()){
    Sync.active=current;
    try{startForegroundService(new Intent(this,Sync.class));}catch(Exception fail){Sync.active=null;current=null;note("Không khởi động được dịch vụ nền");return;}
   }
   controls(false);send.setEnabled(false);status.setText("Đang kết nối…");poll(current);
  }catch(Exception e){note("Kiểm tra cấu hình");}
 }
 void stop(){
  allow.setChecked(false);Session s=current;current=null;timer.removeCallbacksAndMessages(null);controls(true);reset();status.setText("Đã dừng");
  if(s!=null&&s.share)worker.execute(()->{try{s.request(s.me,"DELETE",null);}catch(Exception ignored){}});
 }
 protected void onStop(){
  super.onStop();if(unlocked)lockNow();
 }
 void lockNow(){
  Sync.visible=false;
  if(current!=null&&current==Sync.active){current=null;timer.removeCallbacksAndMessages(null);reset();controls(true);}
  else stop();
  savedKey="";savedUrl="";key.setText("");body.setText("");to.setText("");outgoing="";
  gate();
 }
 protected void onDestroy(){worker.shutdown();super.onDestroy();}
 static class Session {
  final Retry retry=new Retry();
  String grant="";
  JSONObject approvedDraft()throws Exception{
   if(grant.isEmpty())return null;
   JSONObject d=request("/draft"+me.substring(1),"GET",null);
   return d!=null&&grant.equals(d.optString("grant"))&&!d.optString("id").isEmpty()?d:null;
  }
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
  String ticket=grant;if(ticket.isEmpty())return;
  String id=UUID.randomUUID().toString();outgoing=id;
  progress.setText("Đang chuyển yêu cầu…");
  worker.execute(()->{
   if(current!=s)return;
   try{s.request("/draft"+s.other.substring(1),"POST",new JSONObject().put("grant",ticket).put("id",id).put("to",tel).put("body",msg));
    timer.post(()->{if(current==s&&id.equals(outgoing))progress.setText("VPS đã nhận · Đang chờ máy kia duyệt");});
    timer.postDelayed(()->{if(current==s&&id.equals(outgoing)){progress.setText("Chưa có xác nhận. Kiểm tra trước khi gửi lại.");outgoing="";}},45000);
   }catch(Exception e){timer.post(()->{if(current==s&&id.equals(outgoing))progress.setText("Lỗi chuyển yêu cầu. Kiểm tra trước khi thử lại.");});}
  });
 }
 static String date(long time){return new java.text.SimpleDateFormat("dd/MM HH:mm:ss",Locale.US).format(new Date(time));}
 String snapshot(Session s){
  StringBuilder out=new StringBuilder();
  for(int i=0;i<4;i++)if(s.flags[i]){
   out.append(names[i]).append("\n");
   try{
    if(i==0){
     out.append(sims(this));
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
  if(background.isChecked()&&Sync.active!=s){stop();return;}
  worker.execute(()->{
   int delay=12;
   try{
    if(current!=s)return;
    if(s.share){
     String text=snapshot(s);if(current!=s)return;
     s.request(s.me,"POST",report(s,text));
    }
    JSONObject remote=s.read?s.request(s.other,"GET",null):null;
    JSONObject d=s.share?s.approvedDraft():null;
    s.retry.reset();
    timer.post(()->{
     if(current!=s)return;
     status.setText((s.share?"Đang chia sẻ · ":"")+"VPS kết nối lúc "+date(System.currentTimeMillis()));
     info.setText(!s.read?"Chế độ Server":remote==null?"Chờ máy kia hoặc dữ liệu đã hết hạn":"Cập nhật "+date(remote.optLong("time"))+"\n\n"+remote.optString("text"));
     grant=remote==null?"":remote.optString("grant");
     send.setEnabled(s.read&&!grant.isEmpty());
     access.setText(s.read?(grant.isEmpty()?"Máy kia chưa cho phép nhận yêu cầu SMS":"Máy kia đang nhận yêu cầu SMS"):"");
     if(remote!=null&&!outgoing.isEmpty()){
      if(outgoing.equals(remote.optString("submitted"))){progress.setText("Máy kia đã yêu cầu Android gửi SMS. Chưa có xác nhận phát.");outgoing="";}
      else if(outgoing.equals(remote.optString("received")))progress.setText("Máy kia đã nhận · Chờ duyệt");
     }
     if(d!=null&&!d.optString("id").isEmpty()){
      received=d.optString("id");
      if(received.equals(submitted)){pending=null;open.setVisibility(8);fallback.setVisibility(8);draft.setText("Đã chuyển yêu cầu cho Android");return;}
     }
     pending=d;open.setVisibility(d==null?8:0);fallback.setVisibility(d==null?8:0);
     draft.setText(d==null?"":"Bản nháp từ máy kia\n"+d.optString("to")+"\n"+d.optString("body"));
    });
   }catch(Exception e){
    delay=s.retry.fail();
    String message=problem(e)+" · Thử lại sau "+delay+" giây";
    timer.post(()->{if(current==s){reset();status.setText(message);}});
   }
   if(current==s)timer.postDelayed(()->poll(s),delay*1000L);
  });
 }
}
