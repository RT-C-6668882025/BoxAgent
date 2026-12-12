package io.boxagent;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.json.JSONObject;

final class Relay implements AutoCloseable {
    interface Receiver { void receive(JSONObject data) throws Exception; }
    private final LinkCipher cipher;
    private final String incoming, outgoing;
    private final Receiver receiver;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
    private volatile MqttClient client;
    private volatile boolean closed;
    volatile String status = "连接中";
    volatile boolean ready;

    Relay(String code, boolean tv, Receiver receiver) throws Exception {
        cipher = new LinkCipher(code);
        incoming = cipher.topic + (tv ? "/request" : "/reply");
        outgoing = cipher.topic + (tv ? "/reply" : "/request");
        this.receiver = receiver;
        executor.scheduleWithFixedDelay(this::connect,0,8,TimeUnit.SECONDS);
    }

    private void connect() {
        if (closed || (ready && client != null && client.isConnected())) return;
        ready = false;
        release(client);
        if (closed) return;
        try {
            MqttClient connection = new MqttClient("ssl://broker.emqx.io:8883",
                "ba"+UUID.randomUUID().toString().replace("-","").substring(0,20),new MemoryPersistence());
            client = connection;
            connection.setTimeToWait(10000);
            MqttConnectOptions options = new MqttConnectOptions();
            options.setHttpsHostnameVerificationEnabled(true);
            options.setConnectionTimeout(8);
            options.setKeepAliveInterval(30);
            options.setCleanSession(true);
            connection.connect(options);
            if (closed) { release(connection); return; }
            connection.subscribe(incoming,0,(topic,message)->{
                if (closed || message.isRetained() || !incoming.equals(topic)) return;
                try {
                    long now = System.currentTimeMillis();
                    byte[] bytes = cipher.open(topic,message.getPayload(),now);
                    JSONObject data = new JSONObject(new String(bytes,StandardCharsets.UTF_8));
                    long sent = data.getLong("sent");
                    if (sent < now-30000 || sent > now+30000 || closed) return;
                    receiver.receive(data);
                } catch (Exception ignored) { /* Ignore invalid, stale or unauthenticated packets. */ }
            });
            ready = true;
            status = "已连接中转";
        } catch (Exception e) {
            status = "中转连接失败，正在重试 · "+e.getClass().getSimpleName();
        }
    }

    void send(JSONObject data) {
        if (!ready || closed) return;
        try {
            executor.execute(()->{
                if (closed || !ready) return;
                try {
                    byte[] plain = data.toString().getBytes(StandardCharsets.UTF_8);
                    client.publish(outgoing,cipher.seal(outgoing,plain),0,false);
                } catch (Exception e) { ready=false; status="连接中断，正在重试"; }
            });
        } catch (RejectedExecutionException ignored) {}
    }

    static JSONObject packet() throws Exception {
        return new JSONObject().put("sent",System.currentTimeMillis());
    }

    private static void release(MqttClient connection) {
        if(connection==null)return;
        try { connection.disconnectForcibly(0,500); } catch(Exception ignored) {}
        try { connection.close(true); } catch(Exception ignored) {}
    }

    public void close() {
        closed=true;
        ready=false;
        executor.shutdownNow();
        new Thread(()->release(client),"relay-close").start();
    }
}
