import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

class FrontControllerTest {

	private final ByteArrayOutputStream output = new ByteArrayOutputStream();

	private Socket socketSending(String request) throws IOException {
		Socket socket = mock(Socket.class);
		when(socket.getInetAddress()).thenReturn(InetAddress.getLoopbackAddress());
		when(socket.getInputStream()).thenReturn(new ByteArrayInputStream(request.getBytes(StandardCharsets.UTF_8)));
		when(socket.getOutputStream()).thenReturn(output);
		return socket;
	}

	@Test
	void refusesOversizedContentLength() throws IOException {
		for (String length : new String[] {"2147483647", "1048577", "-1", "lots"}) {
			output.reset();
			Socket socket = socketSending("POST /v3/volume HTTP/1.1\r\nContent-Length: " + length + "\r\n\r\n");
			new FrontController(mock(Status.class), new HttpRequest(socket)).run();
			assertEquals("HTTP/1.1 413 Content Too Large", output.toString().split("\r\n")[0]);
			verify(socket).close();
		}
	}

	@Test
	void refusesOversizedHeaders() throws IOException {
		HttpRequest request = new HttpRequest(socketSending("GET /" + "a".repeat(2 * 1024 * 1024)));
		assertThrows(IOException.class, request::readFromSocket);
	}

	@Test
	void setsReadTimeout() throws IOException {
		Socket socket = socketSending("GET /robots.txt HTTP/1.1\r\n\r\n");
		new FrontController(mock(Status.class), new HttpRequest(socket)).run();
		verify(socket).setSoTimeout(30000);
	}

	@Test
	void closesSocketWhenRequestCannotBeParsed() throws IOException {
		Socket socket = socketSending("GET\r\n\r\n");
		new FrontController(mock(Status.class), new HttpRequest(socket)).run();
		verify(socket).close();
	}

	@Test
	void postingToPublicPagesDoesNotChangeState() throws IOException {
		for (String path : new String[] {"/_info", "/robots.txt"}) {
			for (String method : new String[] {"POST", "PUT", "DELETE", "PATCH"}) {
				output.reset();
				Status status = mock(Status.class);
				new FrontController(status, new HttpRequest(socketSending(method + " " + path + " HTTP/1.1\r\n\r\n"))).run();
				assertEquals("HTTP/1.1 405 Method Not Allowed", output.toString().split("\r\n")[0]);
				verify(status, never()).syncToFileSystem();
				verify(status, never()).notifyChange();
			}
		}
	}
}
