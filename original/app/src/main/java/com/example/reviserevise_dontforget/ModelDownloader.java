package com.example.reviserevise_dontforget;

import android.content.Context;
import android.os.AsyncTask;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ModelDownloader {

    public interface DownloadListener {
        void onProgress(int progress);
        void onComplete(boolean success);
    }

    public static void downloadModel(Context context, String downloadUrl, String fileName, DownloadListener listener) {
        new DownloadTask(context, fileName, listener).execute(downloadUrl);
    }

    private static class DownloadTask extends AsyncTask<String, Integer, Boolean> {
        private final Context context;
        private final String fileName;
        private final DownloadListener listener;

        public DownloadTask(Context context, String fileName, DownloadListener listener) {
            this.context = context;
            this.fileName = fileName;
            this.listener = listener;
        }

        @Override
        protected Boolean doInBackground(String... urls) {
            String downloadUrl = urls[0];
            String cookies = "";
            int attempts = 0;

            while (attempts < 3) {
                try {
                    HttpURLConnection connection = null;
                    int redirects = 0;

                    while (redirects < 5) {
                        URL url = new URL(downloadUrl);
                        connection = (HttpURLConnection) url.openConnection();
                        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36");
                        if (!cookies.isEmpty()) {
                            connection.setRequestProperty("Cookie", cookies);
                        }
                        connection.setInstanceFollowRedirects(true);
                        connection.setConnectTimeout(15000);
                        connection.setReadTimeout(15000);
                        connection.connect();

                        // Capture ALL cookies
                        Map<String, List<String>> headerFields = connection.getHeaderFields();
                        List<String> cookiesHeader = headerFields.get("Set-Cookie");
                        if (cookiesHeader != null) {
                            for (String cookie : cookiesHeader) {
                                String cookieBase = cookie.split(";")[0];
                                if (!cookies.contains(cookieBase)) {
                                    if (!cookies.isEmpty()) cookies += "; ";
                                    cookies += cookieBase;
                                }
                            }
                            Log.d("ModelDownloader", "Updated Cookies: " + cookies);
                        }

                        int responseCode = connection.getResponseCode();
                        if (responseCode == HttpURLConnection.HTTP_MOVED_PERM || responseCode == HttpURLConnection.HTTP_MOVED_TEMP || responseCode == 307 || responseCode == 308) {
                            downloadUrl = connection.getHeaderField("Location");
                            redirects++;
                            connection.disconnect();
                            continue;
                        }

                        if (responseCode != HttpURLConnection.HTTP_OK) {
                            Log.e("ModelDownloader", "Server returned HTTP " + responseCode);
                            return false;
                        }

                        String contentType = connection.getContentType();
                        Log.d("ModelDownloader", "Content Type: " + contentType);
                        if (contentType != null && contentType.contains("text/html")) {
                            // Possible Google Drive virus scan warning
                            InputStream is = connection.getInputStream();
                            Scanner s = new Scanner(is).useDelimiter("\\A");
                            String html = s.hasNext() ? s.next() : "";
                            is.close();

                            String token = null;
                            String[] regexes = {
                                    "confirm=([a-zA-Z0-9_-]{4,})", // Token is usually long
                                    "name=\"confirm\" value=\"([^\"]+)\"",
                                    "id=\"confirm\" value=\"([^\"]+)\"",
                                    "confirm=([a-zA-Z0-9_-]+)" // Fallback to short token
                            };

                            for (String regex : regexes) {
                                Matcher matcher = Pattern.compile(regex).matcher(html);
                                if (matcher.find()) {
                                    token = matcher.group(1);
                                    break;
                                }
                            }

                            if (token != null) {
                                Log.d("ModelDownloader", "Found confirmation token: " + token);
                                if (token.length() < 4) {
                                    Log.w("ModelDownloader", "Token is very short, HTML might be unexpected. Snippet: " + 
                                            (html.length() > 500 ? html.substring(0, 500) : html));
                                }
                                if (downloadUrl.contains("confirm=")) {
                                    // Avoid infinite loop if token is same
                                    break;
                                }
                                downloadUrl += (downloadUrl.contains("?") ? "&" : "?") + "confirm=" + token;
                                redirects++;
                                connection.disconnect();
                                continue;
                            } else {
                                Log.e("ModelDownloader", "HTML returned but no token found.");
                                return false;
                            }
                        }
                        break;
                    }

                    if (connection == null || connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                        return false;
                    }

                    int fileLength = connection.getContentLength();
                    InputStream input = new BufferedInputStream(connection.getInputStream(), 8192);
                    File outputFile = new File(context.getFilesDir(), fileName + ".tmp");
                    FileOutputStream output = new FileOutputStream(outputFile);

                    byte[] data = new byte[16384]; // Larger buffer
                    long total = 0;
                    int count;
                    while ((count = input.read(data)) != -1) {
                        total += count;
                        if (fileLength > 0) {
                            publishProgress((int) (total * 100 / fileLength));
                        }
                        output.write(data, 0, count);
                    }

                    output.flush();
                    output.close();
                    input.close();
                    connection.disconnect();

                    File finalFile = new File(context.getFilesDir(), fileName);
                    boolean renamed = outputFile.renameTo(finalFile);
                    if (renamed && finalFile.exists()) {
                        Log.d("ModelDownloader", "Download complete: " + finalFile.length() + " bytes");
                        try (InputStream fis = new FileInputStream(finalFile)) {
                            byte[] magic = new byte[4];
                            if (fis.read(magic) == 4) {
                                String hex = String.format("%02X %02X %02X %02X", magic[0], magic[1], magic[2], magic[3]);
                                Log.d("ModelDownloader", "First 4 bytes: " + hex);
                            }
                        }
                    }
                    return renamed;
                } catch (Exception e) {
                    Log.e("ModelDownloader", "Attempt " + (attempts + 1) + " failed", e);
                    attempts++;
                    try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
                }
            }
            return false;
        }

        @Override
        protected void onProgressUpdate(Integer... progress) {
            if (listener != null) listener.onProgress(progress[0]);
        }

        @Override
        protected void onPostExecute(Boolean success) {
            if (listener != null) listener.onComplete(success);
        }
    }
}
