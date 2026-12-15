package plugin.sample.ping;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 运行时契约夹具：{@code /plugin/demo/ping} 应到达这里。
 */
@RestController
public class PingController {

    /**
     * @return 固定响应
     */
    @GetMapping("/ping")
    public String ping() {
        return "pong";
    }
}
