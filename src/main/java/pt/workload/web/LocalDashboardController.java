package pt.workload.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import pt.workload.data.LocalDashboard;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Path;
import java.util.Set;

@RestController
class LocalDashboardController {
    private final LocalDashboard data;

    LocalDashboardController(@Value("${workload.sync.directory:.workload}") Path directory) {
        data = new LocalDashboard(directory);
    }

    @GetMapping("/api/atividade/real")
    ResponseEntity<?> real(HttpServletRequest request, @RequestParam(required = false) String user) throws IOException {
        if (!InetAddress.getByName(request.getRemoteAddr()).isLoopbackAddress()
                || !Set.of("localhost", "127.0.0.1", "[::1]", "::1").contains(request.getServerName())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        var users = data.users();
        if (user != null && !users.contains(user)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(user == null ? users : data.read(user));
    }
}
