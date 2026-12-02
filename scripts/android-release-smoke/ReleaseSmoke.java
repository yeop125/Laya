package com.music.laya.releaseprobe;

import android.app.*;
import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.media.session.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import java.util.*;

/** Outside the target process: exercises the unmodified, optimized release APK. */
public final class ReleaseSmoke extends Instrumentation {
  private final Bundle result = new Bundle();
  private Bundle arguments;
  public void onCreate(Bundle args) { super.onCreate(args); arguments=args==null?new Bundle():args; start(); }
  private void report(String text) { Bundle b = new Bundle(); b.putString("stream", text + "\n"); sendStatus(0,b); }
  private List<AccessibilityNodeInfo> nodes(AccessibilityNodeInfo root) {
    List<AccessibilityNodeInfo> list=new ArrayList<>();
    if(root!=null) { list.add(root); for(int i=0;i<root.getChildCount();i++) list.addAll(nodes(root.getChild(i))); }
    return list;
  }
  private List<AccessibilityNodeInfo> tree() { return nodes(getUiAutomation().getRootInActiveWindow()); }
  private AccessibilityNodeInfo label(String label) {
    List<AccessibilityNodeInfo> all=tree();
    // Choose the bottom navigation label over an identically named source selector.
    for(int pass=0; pass<2; pass++) {
      AccessibilityNodeInfo chosen=null; int bottom=-1;
      for(AccessibilityNodeInfo n:all) {
        CharSequence value=pass==0?n.getText():n.getContentDescription();
        if(n.isVisibleToUser() && value!=null && label.contentEquals(value)) {
          android.graphics.Rect bounds=new android.graphics.Rect(); n.getBoundsInScreen(bounds);
          if(bounds.bottom>bottom) { chosen=n; bottom=bounds.bottom; }
        }
      }
      if(chosen!=null) return chosen;
    }
    return null;
  }
  private AccessibilityNodeInfo waitLabel(String text) throws Exception {
    long end=SystemClock.uptimeMillis()+20000;
    do { AccessibilityNodeInfo n=label(text); if(n!=null) return n; Thread.sleep(150); } while(SystemClock.uptimeMillis()<end);
    throw new AssertionError("Missing UI: "+text+"; tree="+describe());
  }
  private String describe() { StringBuilder b=new StringBuilder(); for(AccessibilityNodeInfo n:tree()) if(n.getText()!=null) b.append(n.getText()).append(" | "); return b.toString(); }
  private void clickNode(AccessibilityNodeInfo n) throws Exception {
    android.graphics.Rect rect=new android.graphics.Rect(); n.getBoundsInScreen(rect);
    {
      long now=SystemClock.uptimeMillis();
      MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,rect.exactCenterX(),rect.exactCenterY(),0);
      MotionEvent up=MotionEvent.obtain(now,now+80,MotionEvent.ACTION_UP,rect.exactCenterX(),rect.exactCenterY(),0);
      down.setSource(InputDevice.SOURCE_TOUCHSCREEN); up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
      getUiAutomation().injectInputEvent(down,true); getUiAutomation().injectInputEvent(up,true); down.recycle();up.recycle();
    }
    Thread.sleep(900);
  }
  private void click(String text) throws Exception { report("Click "+text); clickNode(waitLabel(text)); }
  private boolean inResults(AccessibilityNodeInfo node) {
    // A restored mini-player can carry the same title while search is still loading.
    // A search hit belongs to the scrollable result list; the mini-player does not.
    for(AccessibilityNodeInfo n=node; n!=null; n=n.getParent())
      if(n.isScrollable() || n.getCollectionInfo()!=null) return true;
    return false;
  }
  private AccessibilityNodeInfo settingsRow(String title) {
    getUiAutomation().clearCache();
    for (AccessibilityNodeInfo node : tree()) {
      if (node.isVisibleToUser() && title.contentEquals(String.valueOf(node.getText())) && inResults(node)) {
        android.graphics.Rect bounds = new android.graphics.Rect();
        node.getBoundsInScreen(bounds);
        android.util.DisplayMetrics metrics = getContext().getResources().getDisplayMetrics();
        if (bounds.centerY() > 100 * metrics.density && bounds.centerY() < metrics.heightPixels - 120 * metrics.density) return node;
      }
    }
    return null;
  }

  private void scrollSettings(boolean forward) throws Exception {
    for (AccessibilityNodeInfo node : tree()) {
      if (node.isScrollable() && node.performAction(forward
          ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) break;
    }
    Thread.sleep(550);
  }

  private void inspectSettings() throws Exception {
    String[][] pages = {
      {"음원과 연결", "재생 경로"}, {"재생", "음원 버전 우선"}, {"플레이어", "플레이어 및 편의 설정"},
      {"홈", "홈 섹션 편집"}, {"테마와 앱", "테마"}, {"다운로드와 저장 공간", "다운로드 음질"},
      {"내 데이터", "Replay"}, {"고급 및 실험적 옵션", "스마트 오디오 정렬"}
    };
    for (String[] page : pages) {
      getUiAutomation().waitForIdle(350, 5000);
      AccessibilityNodeInfo row = settingsRow(page[0]);
      for (int attempt = 0; row == null && attempt < 5; attempt++) {
        scrollSettings(true);
        getUiAutomation().waitForIdle(400, 5000);
        row = settingsRow(page[0]);
      }
      if (row == null) throw new AssertionError("Missing settings row " + page[0] + ": " + describe());
      // Request the row again after scrolling and verify it has stopped moving before tapping.
      android.graphics.Rect before = new android.graphics.Rect(), after = new android.graphics.Rect();
      for (int sample = 0; sample < 8; sample++) {
        row.getBoundsInScreen(before);
        Thread.sleep(200);
        row = settingsRow(page[0]);
        if (row == null) throw new AssertionError("Settings row moved offscreen: " + page[0]);
        row.getBoundsInScreen(after);
        if (before.equals(after)) break;
        if (sample == 7) throw new AssertionError("Settings row did not settle: " + page[0]);
      }
      report("Click Settings / " + page[0] + " at " + after);
      clickNode(row);
      waitLabel(page[1]);
      report("PASS Settings / " + page[0] + " -> " + page[1]);
      getUiAutomation().performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
      Thread.sleep(850);
    }
  }

  private MediaController controller() {
    MediaSessionManager manager=(MediaSessionManager)getContext().getSystemService(Context.MEDIA_SESSION_SERVICE);
    for(MediaController c:manager.getActiveSessions(null)) if("com.music.laya".equals(c.getPackageName())) return c;
    return null;
  }
  private MediaController waitPlayback(int wanted,long min) throws Exception {
    long end=SystemClock.uptimeMillis()+45000;
    do {
      MediaController c=controller(); PlaybackState s=c==null?null:c.getPlaybackState();
      if(s!=null) {
        if(s.getState()==PlaybackState.STATE_ERROR) throw new AssertionError("Playback error: "+s.getErrorMessage());
        long pos=s.getPosition();
        if(s.getState()==PlaybackState.STATE_PLAYING) pos+=(long)((SystemClock.elapsedRealtime()-s.getLastPositionUpdateTime())*s.getPlaybackSpeed());
        if(s.getState()==wanted && pos>=min) return c;
      }
      Thread.sleep(150);
    } while(SystemClock.uptimeMillis()<end);
    throw new AssertionError("Playback did not reach state="+wanted+" min="+min+"; tree="+describe());
  }
  public void onStart() {
    try {
      getUiAutomation().adoptShellPermissionIdentity("android.permission.MEDIA_CONTENT_CONTROL");
      Intent intent=new Intent().setClassName("com.music.laya","com.music.laya.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      getContext().startActivity(intent);
      waitLabel("홈"); Thread.sleep(1500);
      String expected=arguments.getString("expectedProxyScope", "");
      if(!expected.isEmpty()) {
        boolean explore=label("둘러보기")!=null, radio=label("라디오")!=null;
        boolean wanted=!"OFF".equals(expected);
        if(explore!=wanted || radio!=wanted) throw new AssertionError("Wrong tabs for proxy scope "+expected+": "+describe());
        report("PASS proxy "+expected+" has "+(wanted?5:3)+" tabs");
      }
      for(int cycle=0; cycle<3; cycle++) {
        if(label("일반 YouTube 검색")!=null) getUiAutomation().performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        click("보관함"); waitLabel("다운로드");
        click("설정"); waitLabel("음원과 연결");
        click("검색"); waitLabel("YouTube Music"); waitLabel("YouTube");
        report("PASS touch Library -> Settings -> Search cycle "+cycle);
        getUiAutomation().performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); Thread.sleep(500);
      }
      if("true".equals(arguments.getString("navigationOnly"))) {
        result.putString("stream","RELEASE SMOKE PASSED\n"); finish(Activity.RESULT_OK,result); return;
      }
      click("홈"); click("설정"); inspectSettings();
      click("검색"); click("YouTube");
      report("PASS release Home -> Settings -> Sources -> Back -> public Search");
      AccessibilityNodeInfo field=null;
      for(AccessibilityNodeInfo n:tree()) if(n.isEditable()) { field=n;break; }
      if(field==null) throw new AssertionError("Search field missing: "+describe());
      String query="NewJeans Ditto official audio";
      Bundle text=new Bundle(); text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,query);
      if(!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,text)) throw new AssertionError("Cannot enter query");
      Thread.sleep(300);
      if(!field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId())) {
        getUiAutomation().injectInputEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_ENTER),true);
        getUiAutomation().injectInputEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_ENTER),true);
      }
      long end=SystemClock.uptimeMillis()+45000; AccessibilityNodeInfo hit=null;
      do {
        for(AccessibilityNodeInfo n:tree()) {
          String value=n.getText()==null?"":n.getText().toString();
          if(n.isVisibleToUser() && inResults(n) && !n.isEditable() && !value.equals(query) && value.toLowerCase(Locale.ROOT).contains("ditto")) { hit=n;break; }
        }
        if(hit==null) Thread.sleep(200);
      } while(hit==null && SystemClock.uptimeMillis()<end);
      if(hit==null) throw new AssertionError("No public results: "+describe());
      report("PASS live public search: "+hit.getText()); clickNode(hit);
      MediaController c=waitPlayback(PlaybackState.STATE_PLAYING,1000);
      report("PASS release Media3 playback: "+c.getMetadata().getDescription().getTitle());
      c.getTransportControls().seekTo(10000); waitPlayback(PlaybackState.STATE_PLAYING,10000);
      report("PASS seek to 10 seconds");
      c.getTransportControls().pause(); waitPlayback(PlaybackState.STATE_PAUSED,0);
      c.getTransportControls().play(); waitPlayback(PlaybackState.STATE_PLAYING,10000);
      c.getTransportControls().pause();
      report("PASS pause / resume through Android media session");
      result.putString("stream","RELEASE SMOKE PASSED\n"); finish(Activity.RESULT_OK,result);
    } catch(Throwable t) { result.putString("stream","RELEASE SMOKE FAILED: "+t+"\n"+describe()+"\n"); finish(Activity.RESULT_CANCELED,result); }
  }
}
