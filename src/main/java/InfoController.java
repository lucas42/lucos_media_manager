import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.LinkedHashMap;
import com.google.gson.Gson;

/**
 * Handles requests to the /_info endpoint
 */
class InfoController extends Controller {
	public InfoController(Status status, HttpRequest request) {
		super(status, request);
	}
	protected void processRequest() throws IOException {
		// Only reads are accepted: a successful POST would count as a change of state
		if (request.getMethod() == Method.POST || request.getMethod() == Method.PUT || request.getMethod() == Method.DELETE) {
			request.notAllowed(List.of(Method.GET, Method.HEAD));
			return;
		}
		Gson gson = CustomGson.get(status);
		Map<String, Object> output = new LinkedHashMap<String, Object>();
		Map<String, Map<String, Object>> checks = new HashMap<String, Map<String, Object>>();
		Map<String, Map<String, Object>> metrics = new HashMap<String, Map<String, Object>>();
		Map<String, Object> queueCheck = new HashMap<String, Object>();
		queueCheck.put("techDetail", "Queue has at least 5 tracks");
		queueCheck.put("ok", status.getPlaylist().getLength() >= 5);
		queueCheck.put("failThreshold", 3);
		checks.put("queue", queueCheck);
		Map<String, Object> emptyQueueCheck = new HashMap<String, Object>();
		emptyQueueCheck.put("techDetail", "Queue has any tracks");
		emptyQueueCheck.put("ok", status.getPlaylist().getLength() > 0);
		emptyQueueCheck.put("failThreshold", 2);
		checks.put("empty-queue", emptyQueueCheck);
		Map<String, Object> queueMetric = new HashMap<String, Object>();
		queueMetric.put("techDetail", "Number of tracks in queue");
		queueMetric.put("value", status.getPlaylist().getLength());
		metrics.put("queue-length", queueMetric);
		Map<String, String> ci = new HashMap<String, String>();
		ci.put("circle", "gh/lucas42/lucos_media_manager");
		output.put("system", "lucos_media_manager");
		output.put("title", "Media Manager");
		output.put("checks", checks);
		output.put("metrics", metrics);
		output.put("ci", ci);
		request.sendHeaders(200, "OK", "application/json");
		request.writeBody(gson.toJson(output));
		request.close();
	}
}