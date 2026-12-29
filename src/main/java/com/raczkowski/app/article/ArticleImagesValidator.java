package com.raczkowski.app.article;

import com.raczkowski.app.accountPremium.service.SubscriptionService;
import com.raczkowski.app.enums.UserRole;
import com.raczkowski.app.exceptions.ErrorMessages;
import com.raczkowski.app.exceptions.ResponseException;
import com.raczkowski.app.user.AppUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Images between paragraphs are a Premium feature. The cover is free and does not count here.
 */
@Component
@RequiredArgsConstructor
public class ArticleImagesValidator {
    public static final int MAX_IMAGES = 5;

    private static final Pattern IMAGE = Pattern.compile("<(?:img|image)\\b[^>]*", Pattern.CASE_INSENSITIVE);
    private static final Pattern SOURCE =
            Pattern.compile("\\ssrc\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))", Pattern.CASE_INSENSITIVE);

    private final SubscriptionService subscriptionService;

    /**
     * Images that the article already has can always stay, also after Premium ends. Only adding needs Premium.
     */
    public void validate(String content, String previousContent, AppUser user) {
        List<String> images = findImages(content);
        List<String> previous = findImages(previousContent);

        boolean nothingAdded = images.size() <= previous.size() && new HashSet<>(previous).containsAll(images);
        if (images.isEmpty() || nothingAdded) {
            return;
        }
        if (user.getUserRole() != UserRole.ADMIN && !subscriptionService.isSubscriptionActive(user.getId())) {
            throw new ResponseException(ErrorMessages.IMAGES_REQUIRE_PREMIUM);
        }
        if (images.size() > MAX_IMAGES) {
            throw new ResponseException(ErrorMessages.TOO_MANY_IMAGES + MAX_IMAGES);
        }
    }

    private List<String> findImages(String content) {
        List<String> sources = new ArrayList<>();
        if (content == null) {
            return sources;
        }
        Matcher image = IMAGE.matcher(content);
        while (image.find()) {
            Matcher source = SOURCE.matcher(image.group());
            String value = "";
            if (source.find()) {
                value = source.group(1) != null ? source.group(1)
                        : source.group(2) != null ? source.group(2) : source.group(3);
            }
            sources.add(HtmlUtils.htmlUnescape(value));
        }
        return sources;
    }
}
