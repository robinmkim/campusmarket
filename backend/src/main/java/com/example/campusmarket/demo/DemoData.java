package com.example.campusmarket.demo;

import com.example.campusmarket.auth.User;
import com.example.campusmarket.auth.UserRepository;
import com.example.campusmarket.config.AppProperties;
import com.example.campusmarket.listing.Category;
import com.example.campusmarket.listing.CategoryRepository;
import com.example.campusmarket.listing.ItemCondition;
import com.example.campusmarket.listing.Listing;
import com.example.campusmarket.listing.ListingRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Loads made-up people and items. Exists only under the "demo" profile, and does nothing if users already exist. */
@Component
@Profile("demo")
class DemoData implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoData.class);

    record DemoListing(String seller, String category, String title, String description, ItemCondition condition,
            int priceCents) {}

    record Fixture(Map<String, String> people, List<DemoListing> listings) {}

    private final UserRepository users;
    private final CategoryRepository categories;
    private final ListingRepository listings;
    private final PasswordEncoder passwords;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final AppProperties props;
    private final Clock clock;
    private final String password;
    private final Resource fixture;

    DemoData(UserRepository users, CategoryRepository categories, ListingRepository listings, PasswordEncoder passwords,
            JdbcTemplate jdbc, ObjectMapper json, AppProperties props, Clock clock,
            @Value("${campusmarket.demo.user-password}") String password,
            @Value("classpath:demo-data.json") Resource fixture) {
        if (password.length() < 10) {
            throw new IllegalStateException("DEMO_USER_PASSWORD must be at least 10 characters; run scripts/setup.sh");
        }
        this.users = users;
        this.categories = categories;
        this.listings = listings;
        this.passwords = passwords;
        this.jdbc = jdbc;
        this.json = json;
        this.props = props;
        this.clock = clock;
        this.password = password;
        this.fixture = fixture;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        // Two instances starting together take turns; the second then finds users and stops.
        jdbc.execute("select pg_advisory_xact_lock(724001)");
        if (users.count() > 0) {
            return;
        }
        Fixture data;
        try (InputStream in = fixture.getInputStream()) {
            data = json.readValue(in, new TypeReference<>() {});
        }
        String hash = passwords.encode(password);
        Instant now = clock.instant();
        Map<String, User> people = new HashMap<>();
        data.people().forEach((handle, name) -> people.put(handle,
                users.save(new User(handle + "@" + props.allowedEmailDomain(), name, hash, now))));
        Map<String, Category> bySlug = new HashMap<>();
        categories.findAll().forEach(c -> bySlug.put(c.getSlug(), c));
        int age = 0;
        for (DemoListing l : data.listings()) {
            listings.save(new Listing(people.get(l.seller()), bySlug.get(l.category()), l.title(), l.description(),
                    l.condition(), l.priceCents(), now.minus(Duration.ofHours(3L * age++))));
        }
        log.info("Loaded demo data: {} people, {} listings", people.size(), data.listings().size());
    }
}
