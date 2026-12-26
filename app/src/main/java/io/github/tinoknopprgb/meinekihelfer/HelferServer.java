package io.github.tinoknopprgb.meinekihelfer;

import android.content.Context;
import android.os.Build;
import android.os.StatFs;
import android.text.Html;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kleiner Webserver (Port 8790) fuer Meine KI – nimmt leichte Arbeiten ab.
 * GET  /helfer/ping            -> Faehigkeiten + freier Speicher
 * POST /helfer/auftrag {json}  -> web lesen/suchen, pdf text, datei speichern/liste
 */
public class HelferServer {
    private final Context ctx;
    private final int port;
    private volatile boolean laeuft = false;
    private ServerSocket server;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private File speicher;

    public HelferServer(Context ctx, int port) {
        this.ctx = ctx.getApplicationContext();
        this.port = port;
    }

    private File speicher() {
        if (speicher == null) {
            File basis = ctx.getExternalFilesDir(null);
            if (basis == null) basis = ctx.getFilesDir();
            speicher = new File(basis, "Helfer");
            speicher.mkdirs();
        }
        return speicher;
    }

    public void start() {
        if (laeuft) return;
        laeuft = true;
        new Thread(() -> {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(port));
                server = s;
                while (laeuft) {
                    final Socket c;
                    try { c = s.accept(); } catch (Exception e) { break; }
                    pool.execute(() -> behandeln(c));
                }
            } catch (Exception ignored) {
            }
        }).start();
    }

    public void stop() {
        laeuft = false;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
    }

    private static String readLine(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
        }
        if (c == -1 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }

    private void behandeln(Socket sock) {
        try {
            InputStream in = sock.getInputStream();
            String erste = readLine(in);
            if (erste == null) { sock.close(); return; }
            String[] teile = erste.split(" ");
            if (teile.length < 2) { sock.close(); return; }
            String methode = teile[0];
            String pfad = teile[1];
            int laenge = 0;
            String z;
            while ((z = readLine(in)) != null && !z.isEmpty()) {
                if (z.toLowerCase().startsWith("content-length:")) {
                    try { laenge = Integer.parseInt(z.substring(z.indexOf(':') + 1).trim()); } catch (Exception ignored) {}
                }
            }
            String body = "";
            if (laenge > 0) {
                byte[] buf = new byte[laenge];
                int g = 0;
                while (g < laenge) {
                    int r = in.read(buf, g, laenge - g);
                    if (r < 0) break;
                    g += r;
                }
                body = new String(buf, 0, g, "UTF-8");
            }
            JSONObject antwort;
            if ("GET".equals(methode) && pfad.startsWith("/helfer/ping")) {
                antwort = ping();
            } else if ("POST".equals(methode) && pfad.startsWith("/helfer/auftrag")) {
                antwort = auftrag(new JSONObject(body.isEmpty() ? "{}" : body));
            } else {
                antwort = new JSONObject().put("ok", false).put("meldung", "unbekannt");
            }
            senden(sock.getOutputStream(), antwort);
            sock.close();
        } catch (Exception ignored) {
            try { sock.close(); } catch (Exception ignored2) {}
        }
    }

    private void senden(OutputStream out, JSONObject o) throws Exception {
        byte[] b = o.toString().getBytes("UTF-8");
        String kopf = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\n"
            + "Content-Length: " + b.length + "\r\nConnection: close\r\n\r\n";
        out.write(kopf.getBytes("UTF-8"));
        out.write(b);
        out.flush();
    }

    private double freiGb() {
        try {
            StatFs st = new StatFs(speicher().getPath());
            return Math.round(st.getAvailableBytes() / 1e9 * 10) / 10.0;
        } catch (Exception e) {
            return 0.0;
        }
    }

    private JSONObject ping() throws Exception {
        return new JSONObject()
            .put("app", "meine-ki-helfer")
            .put("name", Build.MODEL != null ? Build.MODEL : "TV-Box")
            .put("version", "1.0")
            .put("faehigkeiten", new JSONArray().put("web").put("pdf").put("datei"))
            .put("frei_gb", freiGb())
            .put("token", false);
    }

    private JSONObject auftrag(JSONObject d) {
        String typ = d.optString("typ");
        String a = d.optString("aktion");
        try {
            if ("web".equals(typ) && "lesen".equals(a)) {
                String t = nurText(holen(d.getString("url")));
                return new JSONObject().put("ok", true).put("text", t.length() > 6000 ? t.substring(0, 6000) : t);
            }
            if ("web".equals(typ) && "suchen".equals(a)) {
                return new JSONObject().put("ok", true).put("text", suchen(d.optString("frage")));
            }
            if ("pdf".equals(typ) && "text".equals(a)) {
                byte[] bytes = Base64.decode(d.getString("datei_b64"), Base64.DEFAULT);
                return new JSONObject().put("ok", true).put("text", pdfText(bytes));
            }
            if ("datei".equals(typ) && "speichern".equals(a)) {
                String name = d.optString("name", "datei").replaceAll("[^\\w.\\-]", "_");
                if (name.length() > 80) name = name.substring(0, 80);
                File f = new File(speicher(), name);
                try (FileOutputStream fo = new FileOutputStream(f)) {
                    fo.write(Base64.decode(d.optString("inhalt_b64", ""), Base64.DEFAULT));
                }
                return new JSONObject().put("ok", true).put("pfad", f.getPath());
            }
            if ("datei".equals(typ) && "liste".equals(a)) {
                String[] ls = speicher().list();
                JSONArray arr = new JSONArray();
                if (ls != null) for (String n : ls) arr.put(n);
                return new JSONObject().put("ok", true).put("dateien", arr);
            }
            return new JSONObject().put("ok", false).put("meldung", "Unbekannter Auftrag");
        } catch (Exception e) {
            String m = e.getMessage() == null ? "Fehler" : e.getMessage();
            try { return new JSONObject().put("ok", false).put("meldung", m.length() > 300 ? m.substring(0, 300) : m); }
            catch (Exception ignored) { return new JSONObject(); }
        }
    }

    private String holen(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Meine-KI-Helfer)");
        c.setConnectTimeout(20000);
        c.setReadTimeout(25000);
        c.setInstanceFollowRedirects(true);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        }
    }

    private String nurText(String s) {
        String t = s.replaceAll("(?is)<(script|style|noscript|svg|head).*?</\\1>", " ");
        t = t.replaceAll("(?s)<[^>]+>", " ");
        t = Html.fromHtml(t, Html.FROM_HTML_MODE_LEGACY).toString();
        return t.replaceAll("\\s+", " ").trim();
    }

    private String suchen(String frage) throws Exception {
        String s = holen("https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(frage, "UTF-8"));
        Pattern p = Pattern.compile("(?s)class=\"result__a\" href=\"([^\"]+)\".*?>(.*?)</a>.*?class=\"result__snippet\"[^>]*>(.*?)</a>");
        Matcher m = p.matcher(s);
        StringBuilder out = new StringBuilder();
        int n = 0;
        while (m.find()) {
            String u = m.group(1);
            if (u.contains("uddg=")) {
                u = URLDecoder.decode(u.substring(u.indexOf("uddg=") + 5).split("&")[0], "UTF-8");
            }
            out.append("- ").append(nurText(m.group(2))).append("\n  ").append(u)
               .append("\n  ").append(nurText(m.group(3))).append("\n");
            if (++n >= 6) break;
        }
        return out.length() == 0 ? "Keine Treffer." : out.toString();
    }

    private String pdfText(byte[] bytes) throws Exception {
        com.tom_roush.pdfbox.pdmodel.PDDocument doc =
            com.tom_roush.pdfbox.pdmodel.PDDocument.load(bytes);
        try {
            String t = new com.tom_roush.pdfbox.text.PDFTextStripper().getText(doc);
            return t.length() > 20000 ? t.substring(0, 20000) : t;
        } finally {
            doc.close();
        }
    }
}
