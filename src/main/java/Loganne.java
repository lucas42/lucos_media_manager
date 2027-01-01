import java.net.*;
import java.io.*;
import java.util.*;
import com.google.gson.Gson;

class Loganne {
	private String source;
	private URL endpointUrl;
	private String key;
	static Gson gson = new Gson();
	private static final int TIMEOUT_MS = 5000;

	public Loganne(String sourceService, String endpoint, String loganneKey) throws MalformedURLException {
		source = sourceService;
		endpointUrl = URI.create(endpoint.strip()).toURL();
		// Surrounding whitespace isn't valid in a header. Anything else which isn't would
		// be quoted, key and all, in the error from setting the header, so refuse it here.
		key = loganneKey.strip();
		if (!key.matches("[\\x21-\\x7e]+")) {
			throw new IllegalArgumentException("KEY_LUCOS_LOGANNE has characters which can't be sent in a header");
		}
	}

	/**
	 * Asynchronously sends an event to the loganne service
	 */
	public void post(String type, String humanReadable, String level) {
		post(type, humanReadable, level, null);
	}

	/**
	 * Asynchronously sends an event to the loganne service with additional structured fields
	 */
	public void post(String type, String humanReadable, String level, Map<String, Object> extraFields) {
		Thread thread = new Thread() {
			public void run() {
				try {
					rawPost(type, humanReadable, level, extraFields);
				} catch (Exception e) {
					System.err.println("Can't post " + type + " event to Loganne");
					e.printStackTrace();
				}
			}
		};

		thread.start();
	}

	private void rawPost(String type, String humanReadable, String level, Map<String, Object> extraFields) throws IOException {
		Map<String, Object> postData = new HashMap<String, Object>();
		postData.put("source", source);
		postData.put("type", type);
		postData.put("humanReadable", humanReadable);
		postData.put("level", level);
		if (extraFields != null) {
			postData.putAll(extraFields);
		}
		HttpURLConnection con = (HttpURLConnection) endpointUrl.openConnection();
		con.setRequestMethod("POST");
		con.setRequestProperty("Content-Type", "application/json");
		con.setRequestProperty("User-Agent", source);
		con.setRequestProperty("Authorization", "Bearer " + key);
		// A redirect isn't followed, so the key only goes to the configured endpoint
		con.setInstanceFollowRedirects(false);
		con.setConnectTimeout(TIMEOUT_MS);
		con.setReadTimeout(TIMEOUT_MS);
		con.setDoOutput(true);

		try (OutputStreamWriter osw = new OutputStreamWriter(con.getOutputStream(), "UTF8")) {
			osw.write(gson.toJson(postData));
		}

		int status = con.getResponseCode();
		con.disconnect();
		if (status < 200 || status > 299) {
			throw new IOException("Loganne rejected " + type + " event with status " + status);
		}
	}
}