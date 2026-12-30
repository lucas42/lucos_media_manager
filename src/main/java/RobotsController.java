import java.io.IOException;
import java.util.List;
/**
 * Handles requests for robots.txt
 */
class RobotsController extends Controller {
	public RobotsController(Status status, HttpRequest request) {
		super(status, request);
	}
	protected void processRequest() throws IOException {
		// Only reads are accepted: a successful POST would count as a change of state
		List<Method> supportedMethods = List.of(Method.GET, Method.HEAD);
		if (!supportedMethods.contains(request.getMethod())) {
			request.notAllowed(supportedMethods);
			return;
		}
		request.sendHeaders(200, "OK", "text/plain");
		request.writeBody("User-agent: *");
		request.writeBody("Disallow: /");
		request.close();
	}
}