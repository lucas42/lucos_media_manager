import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import java.net.*;
import java.io.*;
import java.util.Map;
import java.util.concurrent.TimeUnit;

class LoganneTest {

	private String capturePostedBody(int port, Runnable postAction) throws Exception {
		try (ServerSocket serverSocket = new ServerSocket(port)) {
			postAction.run();

			try (Socket socket = serverSocket.accept()) {
				InputStream is = socket.getInputStream();
				String rawRequest = "";
				for (int nextByte = is.read(); nextByte > -1; nextByte = is.read()) {
					rawRequest += (char) nextByte;
					if ((char) nextByte == '}')
						break;
				}

				// Send simple response, to prevent errors being logged
				OutputStreamWriter osw = new OutputStreamWriter(socket.getOutputStream(), "UTF8");
				osw.write("HTTP/1.1 202 Accepted\r\n");
				osw.close();

				String[] lines = rawRequest.split("\r\n");
				assertEquals("POST /events HTTP/1.1", lines[0]);
				return lines[lines.length - 1];
			}
		}
	}

	@Test
	void postEvent() throws Exception {
		String body = capturePostedBody(7999, () -> {
			try {
				Loganne loganne = new Loganne("lucos_media_test", "http://localhost:7999/events", "test-key");
				loganne.post("TestType", "A little message", "routine");
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		assertTrue(body.contains("\"source\":\"lucos_media_test\""), "body should contain source");
		assertTrue(body.contains("\"type\":\"TestType\""), "body should contain type");
		assertTrue(body.contains("\"humanReadable\":\"A little message\""), "body should contain humanReadable");
		assertTrue(body.contains("\"level\":\"routine\""), "body should contain level");
	}

	@Test
	void postEventWithStructuredFields() throws Exception {
		String body = capturePostedBody(7998, () -> {
			try {
				Loganne loganne = new Loganne("lucos_media_test", "http://localhost:7998/events", "test-key");
				loganne.post("collectionSwitch", "Switched to collection Robots", "routine", Map.of(
						"slug", "robots",
						"name", "Robots",
						"collectionSize", 42
				));
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		// Verify required base fields
		assertTrue(body.contains("\"source\":\"lucos_media_test\""), "body should contain source");
		assertTrue(body.contains("\"type\":\"collectionSwitch\""), "body should contain type");
		assertTrue(body.contains("\"humanReadable\":\"Switched to collection Robots\""), "body should contain humanReadable");
		// Verify level and structured fields are included
		assertTrue(body.contains("\"level\":\"routine\""), "body should contain level");
		assertTrue(body.contains("\"slug\":\"robots\""), "body should contain slug");
		assertTrue(body.contains("\"name\":\"Robots\""), "body should contain name");
		assertTrue(body.contains("\"collectionSize\":42"), "body should contain collectionSize");
	}

	/** Answers one event with the given status, returning the request's headers and what was logged */
	private String[] postAndRespond(String status) throws Exception {
		PrintStream originalErr = System.err;
		ByteArrayOutputStream logged = new ByteArrayOutputStream();
		System.setErr(new PrintStream(logged, true));
		try (ServerSocket serverSocket = new ServerSocket(0)) {
			new Loganne("lucos_media_test", "http://localhost:" + serverSocket.getLocalPort() + "/events", " test-key\n")
					.post("deviceSwitch", "A little message", "routine");
			String headers = "";
			try (Socket socket = serverSocket.accept()) {
				BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF8"));
				int length = 0;
				for (String line = reader.readLine(); !line.isEmpty(); line = reader.readLine()) {
					headers += line + "\n";
					if (line.toLowerCase().startsWith("content-length:")) length = Integer.parseInt(line.substring(15).trim());
				}
				for (int i = 0; i < length; i++) reader.read();
				socket.getOutputStream().write(("HTTP/1.1 " + status + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes("UTF8"));
			}
			for (int i = 0; i < 100 && !status.startsWith("202") && !logged.toString().contains("rejected"); i++) Thread.sleep(20);
			return new String[] {headers, logged.toString()};
		} finally {
			System.setErr(originalErr);
		}
	}

	@Test
	void sendsKey() throws Exception {
		String[] result = postAndRespond("202 Accepted");
		assertTrue(result[0].contains("Authorization: Bearer test-key\n"), "key should be sent");
	}

	@Test
	void logsRejectedEventWithoutKey() throws Exception {
		String[] result = postAndRespond("401 Unauthorized");
		assertTrue(result[1].contains("Loganne rejected deviceSwitch event with status 401"), result[1]);
		assertFalse(result[1].contains("test-key"), "key shouldn't be logged");
	}

	@Test
	void refusesKeyWhichCantBeSentWithoutQuotingIt() {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> new Loganne("lucos_media_test", "http://localhost/events", "test\nkey"));
		assertFalse(error.getMessage().contains("test"), "key shouldn't be quoted");
	}

	@Test
	void refusesToStartWithoutEndpointOrKey() throws Exception {
		for (String missing : new String[] {"LOGANNE_ENDPOINT", "KEY_LUCOS_LOGANNE"}) {
			for (String value : new String[] {null, " "}) {
				ProcessBuilder builder = new ProcessBuilder(System.getProperty("java.home") + "/bin/java",
						"-cp", System.getProperty("java.class.path"), "Manager");
				Map<String, String> env = builder.environment();
				env.put("PORT", "0");
				env.put("CLIENT_KEYS", "test:test=test");
				env.put("STATE_DIR", "/tmp");
				env.put("LOGANNE_ENDPOINT", "http://localhost/events");
				env.put("KEY_LUCOS_LOGANNE", "test-key");
				if (value == null) env.remove(missing);
				else env.put(missing, value);
				Process process = builder.redirectErrorStream(true).start();
				assertTrue(process.waitFor(20, TimeUnit.SECONDS), "should exit");
				assertEquals(1, process.exitValue());
				String output = new String(process.getInputStream().readAllBytes());
				assertTrue(output.contains("FATAL: No " + missing + " environment variable specified"), output);
			}
		}
	}
}
