package com.quizverse.leaderboard.api;

import com.quizverse.chassis.security.CurrentUser;
import com.quizverse.leaderboard.app.LeaderboardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/leaderboards")
public class LeaderboardController {

    private final LeaderboardService boards;

    public LeaderboardController(LeaderboardService boards) {
        this.boards = boards;
    }

    @GetMapping("/quizzes/{quizId}")
    public LeaderboardService.Board board(@PathVariable String quizId, @RequestParam(required = false) Long seasonId) {
        return boards.board(quizId, seasonId, CurrentUser.idOrNull());
    }

    @GetMapping("/seasons")
    public List<Map<String, Object>> seasons() {
        return boards.seasons();
    }

    @GetMapping("/me/rewards")
    public List<Map<String, Object>> myRewards() {
        return boards.rewardsOf(CurrentUser.id());
    }

    // ---------------- admin ----------------

    @PostMapping("/admin/seasons/close")
    public Map<String, Object> close() {
        return boards.closeSeason();
    }

    @GetMapping("/admin/rewards")
    public List<Map<String, Object>> rewards() {
        return boards.recentRewards();
    }
}
