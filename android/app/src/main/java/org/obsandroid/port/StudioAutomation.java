// SPDX-License-Identifier: GPL-2.0-or-later
package org.obsandroid.port;

import android.content.Context;
import android.media.midi.*;
import android.net.*;
import android.os.*;
import io.flutter.plugin.common.MethodChannel;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ExecutorService;

/** All configuration belongs to this studio session. No background timer when disarmed. */
final class StudioAutomation {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Context app;
    private final ExecutorService engine;
    private final MidiManager midi;
    private MidiDevice device;
    private MidiOutputPort port;
    private ConnectivityManager.NetworkCallback network;
    private volatile int version;
    private Map<String,Object> config = new HashMap<>();
    private boolean closed;
    private long lastMidi;
    private DirectorPolicy speaker;
    private int interval;
    private boolean nextB;
    private String mode="off", sceneA, sceneB, inputA, inputB;

    StudioAutomation(Context context,ExecutorService e) {
        app=context.getApplicationContext();
        engine=e;
        midi=app.getSystemService(MidiManager.class);
    }
    private String str(String key) { return String.valueOf(config.getOrDefault(key,"")); }
    private int number(String key,int fallback) {
        Object value=config.get(key);
        return value instanceof Number ? ((Number)value).intValue() : fallback;
    }
    private MidiDeviceInfo[] inputs() {
        return midi==null ? new MidiDeviceInfo[0] : midi.getDevices();
    }
    Map<String,Object> state(){
        Map<String,Object> out=new HashMap<>(config);
        List<Map<String,Object>> devices=new ArrayList<>();
        for (MidiDeviceInfo info:inputs()) {
            for(int i=0;i<info.getOutputPortCount();i++) {
                Map<String,Object> row = new HashMap<>();
                row.put("key",info.getId()+"/"+i);
                row.put("label",info.getProperties().getString(MidiDeviceInfo.PROPERTY_NAME,"MIDI")+" · "+(i+1));
                devices.add(row);
            }
        }
        out.put("devices",devices);
        out.put("connected",port!=null);
        out.put("mode",mode);
        return out;
    }
    private void scene(String name) {
        final int id=version;
        if (closed || name.isEmpty() || engine.isShutdown()) return;
        engine.execute(()->{
            if (id!=version || ObsPcRemoteClient.get().isConnected()) return;
            try {
                NativeBridge.flutterExecuteAction(new JSONObject().put("action","director_scene").put("scene",name).toString());
            } catch(Exception ignored) {}
        });
    }
    private static double volume(JSONObject levels,String src) {
        JSONArray a=levels.optJSONArray(src);
        return a==null ? -60 : Math.max(a.optDouble(0,-60),a.optDouble(1,-60));
    }
    private final Runnable tick=new Runnable() {
        @Override public void run() {
            if (closed || engine.isShutdown()) return;
            if ("timer".equals(mode)) {
                scene(nextB ? sceneB : sceneA);
                nextB=!nextB;
                main.postDelayed(this,interval);
            } else if ("voice".equals(mode)) {
                int id=version;
                engine.execute(()-> {
                    if(id!=version) return;
                    JSONObject result;
                    try { result=new JSONObject(NativeBridge.flutterGetAudioLevels()); }
                    catch(Exception ignored) {result=new JSONObject();}
                    final JSONObject levels=result;
                    main.post(()->{
                        if(closed || version!=id) return;
                        int winner=speaker.voice(volume(levels,inputA),volume(levels,inputB),SystemClock.elapsedRealtime());
                        if(winner!=0) scene(winner==1 ? sceneA : sceneB);
                        main.postDelayed(this,250);
                    });
                });
            }
        }
    };
    void configure(Map<String,Object> values,MethodChannel.Result result) {
        if(closed) {result.error("closed","Estudio cerrado",null);return;}
        stop();
        config=new HashMap<>(values);
        sceneA=str("sceneA"); sceneB=str("sceneB");
        inputA=str("inputA"); inputB=str("inputB");
        interval=Math.max(3,Math.min(3600,number("seconds",15)))*1000;
        nextB=true;
        if(!"off".equals(str("mode")) && (sceneA.isEmpty() || sceneB.isEmpty() || sceneA.equals(sceneB))) {
            result.error("scene","Select two different scenes",null);return;
        }
        if("voice".equals(str("mode")) && (inputA.isEmpty() || inputB.isEmpty() || inputA.equals(inputB))) {
            result.error("audio","Select two different audio inputs",null);return;
        }
        if (Boolean.TRUE.equals(config.get("reconnect"))) {
            network=new ConnectivityManager.NetworkCallback(){
                @Override public void onAvailable(Network net){ NativeBridge.routeAvailable(); }
            };
            app.getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(network);
        }
        ThermalController.setMobileAlerts(Boolean.TRUE.equals(config.get("alerts")));
        mode=str("mode");
        if ("timer".equals(mode)) main.postDelayed(tick,interval);
        if ("voice".equals(mode)) { speaker=new DirectorPolicy(); main.post(tick); }
        if (!"midi".equals(mode)) {result.success(state());return;}
        final int id=version;
        for(MidiDeviceInfo info:inputs()) {
            for(int i=0;i<info.getOutputPortCount();i++) {
                if (!(info.getId()+"/"+i).equals(str("device"))) continue;
                final int portId=i;
                final int keyA=number("keyA",60),keyB=number("keyB",62);
                midi.openDevice(info, opened->{
                    if (closed || id!=version) {
                        if(opened!=null) try {opened.close();}catch(IOException ignored){}
                        result.error("midi","Connection cancelled",null); return;
                    }
                    device=opened;
                    port=device==null ? null : device.openOutputPort(portId);
                    if(port==null) { stop(); result.error("midi","MIDI port unavailable",null);return; }
                    port.connect(new MidiReceiver(){
                        final DirectorPolicy.Midi parser=new DirectorPolicy.Midi();
                        @Override public void onSend(byte[] data,int offset,int count,long timestamp){
                            for(int j=offset;j<offset+count;j++) {
                                int key=parser.accept(data[j]&255);
                                if(key<0 || (key!=keyA && key!=keyB)) continue;
                                long now=SystemClock.elapsedRealtime();
                                if(now-lastMidi<120) continue;
                                lastMidi=now;
                                main.post(()->{if(id==version) scene(key==keyA ? sceneA : sceneB);});
                            }
                        }
                    });
                    result.success(state());
                },main);
                return;
            }
        }
        stop();
        result.error("midi","Connect a MIDI device and reopen the panel",null);
    }
    private void stop(){
        ++version;
        mode="off";
        config.clear();
        main.removeCallbacks(tick);
        if(port!=null) try{port.close();}catch(IOException ignored){}
        if(device!=null) try{device.close();}catch(IOException ignored){}
        device=null;port=null;
        if(network!=null) try{app.getSystemService(ConnectivityManager.class).unregisterNetworkCallback(network);}
            catch(RuntimeException ignored){}
        network=null;
        ThermalController.setMobileAlerts(false);
    }
    void close(){ closed=true; stop(); }
}
