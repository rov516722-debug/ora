package com.ytclone.config;

import com.ytclone.entity.Comment;
import com.ytclone.entity.Subscription;
import com.ytclone.entity.UserAccount;
import com.ytclone.entity.Video;
import com.ytclone.repository.CommentRepository;
import com.ytclone.repository.SubscriptionRepository;
import com.ytclone.repository.UserAccountRepository;
import com.ytclone.repository.VideoRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DataSeeder implements CommandLineRunner {

    private final UserAccountRepository userRepository;
    private final VideoRepository videoRepository;
    private final CommentRepository commentRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(
            UserAccountRepository userRepository,
            VideoRepository videoRepository,
            CommentRepository commentRepository,
            SubscriptionRepository subscriptionRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.videoRepository = videoRepository;
        this.commentRepository = commentRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }

        UserAccount demo = createUser("demo", "demo@ytclone.dev", "Demo Creator", "#ef4444",
                "Demo account for uploading videos, commenting, and subscribing.");
        UserAccount codeCraft = createUser("codecraft", "codecraft@ytclone.dev", "CodeCraft", "#3b82f6",
                "Spring Boot, Oracle Database, and backend architecture deep dives.");
        UserAccount cinemaLab = createUser("cinemalab", "cinema@ytclone.dev", "Cinema Lab", "#8b5cf6",
                "Open-source short films, animation reels, and filmmaking tutorials.");
        UserAccount nature4k = createUser("nature4k", "nature@ytclone.dev", "Nature 4K", "#22c55e",
                "Relaxing landscapes, wildlife, and ambient soundscapes.");
        UserAccount devopsHub = createUser("devopshub", "devops@ytclone.dev", "DevOps Hub", "#f97316",
                "Docker, Kubernetes, CI/CD, and cloud database operations.");
        UserAccount lofiStudio = createUser("lofistudio", "lofi@ytclone.dev", "LoFi Studio", "#ec4899",
                "24/7 chill beats, mixes, and music production sessions.");

        Video v1 = createVideo(
                "Big Buck Bunny — Open Movie Short Film [Official 4K]",
                "A classic open-source animated short film from the Blender Foundation. Streamed smoothly via HTML5 video in our Spring Boot + Oracle YouTube clone.",
                "Entertainment",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/BigBuckBunny.jpg",
                596, 148200, cinemaLab
        );

        Video v2 = createVideo(
                "Spring Boot 3 + Oracle 23ai Full-Stack Architecture",
                "Learn how to design clean REST APIs, JPA entities with Oracle IDENTITY columns, and HTTP Range video streaming in Spring Boot.",
                "Programming",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ElephantsDream.jpg",
                653, 84510, codeCraft
        );

        Video v3 = createVideo(
                "Sintel — Fantasy Animated Short Film [Full Movie]",
                "A lonely young woman, Sintel, helps and befriends a dragon, whom she calls Scales. An open-source Blender Foundation production.",
                "Gaming",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/Sintel.jpg",
                888, 231400, cinemaLab
        );

        Video v4 = createVideo(
                "Docker Compose for Oracle Database Free in 60 Seconds",
                "Spin up Oracle Database 23ai Free locally with persistent volumes, healthchecks, and automatic schema initialization.",
                "Programming",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerBlazes.jpg",
                293, 42900, devopsHub
        );

        Video v5 = createVideo(
                "Tears of Steel — Sci-Fi VFX Showcase (Full Course)",
                "In an apocalyptic future, a group of soldiers and scientists takes refuge in Amsterdam to try to stop an army of robots.",
                "Science",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/TearsOfSteel.jpg",
                734, 433000, cinemaLab
        );

        Video v6 = createVideo(
                "Mountain Horizon — Late Night Chill Beats & Mixes",
                "Take a break from coding with calm visuals and relaxing atmosphere.",
                "Music",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerEscapes.jpg",
                860, 61250, lofiStudio
        );

        Video v7 = createVideo(
                "Exploring Hidden Mountain Trails — 4K Travel Documentary",
                "Journey through untouched trails, lush valleys, and dramatic cliffs in stunning high definition.",
                "Podcasts",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerFun.jpg",
                4636, 23400, nature4k
        );

        Video v8 = createVideo(
                "Subaru Outback On Street And Dirt — Cinema Camera Test",
                "Testing dynamic range, stabilization, and color grading on mountain roads.",
                "Live",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/SubaruOutbackOnStreetAndDirt.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/SubaruOutbackOnStreetAndDirt.jpg",
                594, 9400, nature4k
        );

        Video v9 = createVideo(
                "Building High-Throughput Video Streaming APIs in Java",
                "Deep dive into HTTP 206 Partial Content, Spring ResourceRegion, and Oracle query optimization.",
                "Programming",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerJoyrides.jpg",
                1420, 75100, codeCraft
        );

        addComment(v1, codeCraft, "Still one of the best open-source animated shorts ever made!");
        addComment(v1, demo, "The video playback and scrubbing feel super snappy.");
        addComment(v2, devopsHub, "Using GENERATED BY DEFAULT AS IDENTITY in Oracle is so much cleaner than legacy sequences.");
        addComment(v2, demo, "Subscribed! Would love a follow-up on Oracle indexing for search queries.");

        subscribe(demo, codeCraft);
        subscribe(demo, cinemaLab);
        subscribe(demo, lofiStudio);
        subscribe(demo, nature4k);
        subscribe(demo, devopsHub);
        subscribe(codeCraft, devopsHub);
    }

    private UserAccount createUser(String username, String email, String displayName, String color, String desc) {
        UserAccount user = new UserAccount();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("password123"));
        user.setDisplayName(displayName);
        user.setAvatarColor(color);
        user.setDescription(desc);
        return userRepository.save(user);
    }

    private Video createVideo(
            String title, String desc, String category, String url, String thumbUrl,
            int duration, long views, UserAccount channel
    ) {
        Video v = new Video();
        v.setTitle(title);
        v.setDescription(desc);
        v.setCategory(category);
        v.setVideoSource(url);
        v.setThumbnailSource(thumbUrl);
        v.setLocalFile(false);
        v.setDurationSeconds(duration);
        v.setViewsCount(views);
        v.setChannel(channel);
        return videoRepository.save(v);
    }

    private void addComment(Video video, UserAccount user, String text) {
        Comment c = new Comment();
        c.setVideo(video);
        c.setUser(user);
        c.setContent(text);
        commentRepository.save(c);
    }

    private void subscribe(UserAccount subscriber, UserAccount channel) {
        Subscription s = new Subscription();
        s.setSubscriber(subscriber);
        s.setChannel(channel);
        subscriptionRepository.save(s);
    }
}
