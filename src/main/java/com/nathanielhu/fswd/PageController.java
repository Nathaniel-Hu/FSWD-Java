package com.nathanielhu.fswd;

import java.security.Principal;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.nathanielhu.fswd.blog.BlogPostService;
import com.nathanielhu.fswd.comment.CommentService;
import com.nathanielhu.fswd.content.PagesProperties;
import com.nathanielhu.fswd.i18n.SupportedLocales;
import com.nathanielhu.fswd.limits.AttemptLimits;
import com.nathanielhu.fswd.scripture.ScriptureService;
import com.nathanielhu.fswd.user.BlockService;
import com.nathanielhu.fswd.user.FollowService;
import com.nathanielhu.fswd.user.PublicProfile;
import com.nathanielhu.fswd.user.UserAccountService;

/**
 * Serves the site's pages. Each method returns the name of a template in
 * {@code src/main/resources/templates}. The simple pages also get their content
 * (from projects.yml, blog.yml, resume.yml, scripture.yml, discover.yml) as {@code ${page}}.
 */
@Controller
public class PageController {

    private final PagesProperties pages;
    private final ScriptureService scriptures;
    private final BlogPostService posts;
    private final CommentService comments;
    private final UserAccountService accounts;
    private final FollowService follows;
    private final BlockService blocks;
    private final AttemptLimits limits;

    public PageController(PagesProperties pages, ScriptureService scriptures, BlogPostService posts,
            CommentService comments, UserAccountService accounts, FollowService follows, BlockService blocks,
            AttemptLimits limits) {
        this.pages = pages;
        this.scriptures = scriptures;
        this.posts = posts;
        this.comments = comments;
        this.accounts = accounts;
        this.follows = follows;
        this.blocks = blocks;
        this.limits = limits;
    }

    @GetMapping("/")
    public String home() {
        return "index";
    }

    @GetMapping("/projects")
    public String projects(Model model) {
        model.addAttribute("page", pages.projects().in(SupportedLocales.current()));
        return "projects";
    }

    /**
     * All posts, newest first, with their comments. Logged-in users also get a comment form,
     * and the admin gets the form and buttons to change posts.
     */
    @GetMapping("/blog")
    public String blog(Model model, HttpServletRequest request) {
        model.addAttribute("page", pages.blog().in(SupportedLocales.current()));
        model.addAttribute("posts", posts.findAll());
        model.addAttribute("comments", comments.findAllByPost());
        model.addAttribute("isAdmin", request.isUserInRole("ADMIN"));
        return "blog";
    }

    @GetMapping("/resume")
    public String resume(Model model) {
        model.addAttribute("page", pages.resume().in(SupportedLocales.current()));
        return "resume";
    }

    /**
     * The first scripture is picked here so the page works without JavaScript;
     * the "Show another" button then fetches more from the API. A logged-in admin
     * also gets the "Add a scripture" form.
     */
    @GetMapping("/scripture")
    public String scripture(Model model, HttpServletRequest request) {
        model.addAttribute("page", pages.scripture().in(SupportedLocales.current()));
        model.addAttribute("scripture", scriptures.random().orElse(null));
        model.addAttribute("isAdmin", request.isUserInRole("ADMIN"));
        return "scripture";
    }

    /**
     * Only for logged-in users (see SecurityConfig). The Feed tab shows their own and other people's
     * profiles, without the private fields.
     */
    @GetMapping("/discover")
    public String discover(Model model, Principal user, @RequestParam(required = false) String q) {
        model.addAttribute("myProfile", accounts.publicProfile(user.getName()));
        model.addAttribute("otherProfiles", matching(
                without(accounts.otherPublicProfiles(user.getName()), blocks.hiddenFrom(user.getName())), q));
        model.addAttribute("followed", follows.followedBy(user.getName()));
        return discoverTab("feed", q, model);
    }

    /** The Follow button on a profile card in the feed. */
    @PostMapping("/discover/follow")
    public String follow(@RequestParam String username, Principal user) {
        follows.follow(user.getName(), username);
        return backToCard(username);
    }

    /**
     * The Unfollow button on a profile card, in the feed or (tab=following) on the Following tab,
     * where it goes back to that tab: the card is gone, so there's nothing to scroll to.
     */
    @PostMapping("/discover/unfollow")
    public String unfollow(@RequestParam String username, @RequestParam(required = false) String tab,
            Principal user) {
        follows.unfollow(user.getName(), username);
        return "following".equals(tab) ? "redirect:" + tabPath(tab) : backToCard(username);
    }

    // Back to the feed, scrolled to the card whose button was pressed. The username comes from the request,
    // so it's only put in the address if it can be a username at all.
    private static String backToCard(String username) {
        String name = username.strip().toLowerCase(Locale.ROOT);
        return name.matches("[a-z0-9_\\-]{1,30}") ? "redirect:/discover#profile-" + name : "redirect:/discover";
    }

    /** The Followers tab: the people who follow the user. */
    @GetMapping("/discover/followers")
    public String discoverFollowers(Model model, Principal user, @RequestParam(required = false) String q) {
        model.addAttribute("followerProfiles", matching(
                without(follows.followerProfiles(user.getName()), blocks.hiddenFrom(user.getName())), q));
        return discoverTab("followers", q, model);
    }

    /** The Following tab: the people the user follows, each with an Unfollow button. */
    @GetMapping("/discover/following")
    public String discoverFollowing(Model model, Principal user, @RequestParam(required = false) String q) {
        model.addAttribute("followingProfiles", matching(
                without(follows.followingProfiles(user.getName()), blocks.hiddenFrom(user.getName())), q));
        return discoverTab("following", q, model);
    }

    /** The Blocked tab: the people the user has blocked, each with an Unblock button. */
    @GetMapping("/discover/blocked")
    public String discoverBlocked(Model model, Principal user, @RequestParam(required = false) String q) {
        // Someone who blocked the user back isn't shown either, until they unblock the user
        model.addAttribute("blockedProfiles", matching(
                without(blocks.blockedProfiles(user.getName()), blocks.blockersOf(user.getName())), q));
        return discoverTab("blocked", q, model);
    }

    /**
     * The Block button on a profile card. The card is gone from its tab afterwards (the person is on
     * the Blocked tab now), so it goes back to the tab it came from, which is in {@code tab}.
     */
    @PostMapping("/discover/block")
    public String block(@RequestParam String username, @RequestParam(required = false) String tab,
            Principal user) {
        blocks.block(user.getName(), username);
        return "redirect:" + tabPath(tab);
    }

    /** The Unblock button on the Blocked tab. */
    @PostMapping("/discover/unblock")
    public String unblock(@RequestParam String username, Principal user) {
        blocks.unblock(user.getName(), username);
        return "redirect:/discover/blocked";
    }

    // The address of a tab to go back to. tab comes from the request, so anything unknown is the feed.
    private static String tabPath(String tab) {
        return switch (tab == null ? "" : tab) {
            case "followers" -> "/discover/followers";
            case "following" -> "/discover/following";
            case "blocked" -> "/discover/blocked";
            default -> "/discover";
        };
    }

    private static List<PublicProfile> without(List<PublicProfile> profiles, Set<String> hidden) {
        return profiles.stream().filter(profile -> !hidden.contains(profile.username())).toList();
    }

    // Only the profiles whose username or tag contains the search text, ignoring case; all of them if there's none.
    // Each profile is looked at once, so nobody is listed twice. Whether a profile can be found by its username
    // or its tags, and which tags it has, is up to its owner (see PublicProfile.foundBy).
    private static List<PublicProfile> matching(List<PublicProfile> profiles, String query) {
        String text = searchText(query);
        return text.isEmpty() ? profiles : profiles.stream()
                .filter(profile -> profile.foundBy(text))
                .toList();
    }

    private static String searchText(String query) {
        return query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
    }

    // tab is "feed", "followers", "following" or "blocked": the template shows that tab's content and marks its link.
    // query is the search text, which the search box shows again; the search form goes back to the tab's own address.
    private String discoverTab(String tab, String query, Model model) {
        model.addAttribute("page", pages.discover().in(SupportedLocales.current()));
        model.addAttribute("tab", tab);
        model.addAttribute("tabPath", tabPath(tab));
        model.addAttribute("query", query == null ? "" : query.strip());
        return "discover";
    }

    /**
     * Login form. Spring Security handles the form's POST (see SecurityConfig).
     * {@code from} is the page to go back to afterwards; the form passes it along.
     * After too many wrong passwords, the page says how long to wait (see LoginProvider).
     */
    @GetMapping("/login")
    public String login(Model model, @RequestParam(required = false) String from, HttpServletRequest request) {
        model.addAttribute("from", from);
        model.addAttribute("waitMinutes", limits.wrongPasswords().waitMinutes(request.getRemoteAddr()));
        return "login";
    }
}
