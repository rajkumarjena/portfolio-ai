package com.artech.portfolio.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Central web wiring for the Thymeleaf front-end (CONSISTENCY.md 1 / 5).
 *
 * Every page URL stays exactly what it was when the pages were plain static
 * HTML, so bookmarks, the login ?next= deep links and the in-app navigation
 * keep working - the pages are now rendered through the shared layout instead
 * of being self-contained files.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final CurrentUserInterceptor currentUserInterceptor;

    public WebConfig(CurrentUserInterceptor currentUserInterceptor) {
        this.currentUserInterceptor = currentUserInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(currentUserInterceptor);
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("index");
        registry.addViewController("/index.html").setViewName("index");

        registry.addViewController("/login.html").setViewName("login");
        registry.addViewController("/register.html").setViewName("register");
        registry.addViewController("/forgot-password.html").setViewName("forgot-password");
        registry.addViewController("/reset-password.html").setViewName("reset-password");

        registry.addViewController("/admin-users.html").setViewName("admin-users");
        registry.addViewController("/admin-db-backup.html").setViewName("admin-db-backup");
        registry.addViewController("/admin-db-query.html").setViewName("admin-db-query");

        registry.addViewController("/app-client-config.html").setViewName("app-client-config");
        registry.addViewController("/app-client-view.html").setViewName("app-client-view");
        registry.addViewController("/app-param-config.html").setViewName("app-param-config");
        // CRED_V1: the Credential Vault, under the Application group.
        registry.addViewController("/app-credential-vault.html").setViewName("app-credential-vault");

        registry.addViewController("/bonds/bond-form.html").setViewName("bonds/bond-form");
        registry.addViewController("/bonds/bond-view.html").setViewName("bonds/bond-view");
        registry.addViewController("/bonds/bond-return-report.html").setViewName("bonds/bond-return-report");
        registry.addViewController("/bonds/bond-sip.html").setViewName("bonds/bond-sip");

        registry.addViewController("/fds/fd-form.html").setViewName("fds/fd-form");
        registry.addViewController("/fds/fd-view.html").setViewName("fds/fd-view");

        // FIX_INCOME_V1: provident funds - EPF and PPF.
        registry.addViewController("/pf/epf-account.html").setViewName("pf/epf-account");
        registry.addViewController("/pf/epf-contribution.html").setViewName("pf/epf-contribution");
        registry.addViewController("/pf/epf-view.html").setViewName("pf/epf-view");
        registry.addViewController("/pf/ppf-account.html").setViewName("pf/ppf-account");
        registry.addViewController("/pf/ppf-deposit.html").setViewName("pf/ppf-deposit");
        registry.addViewController("/pf/ppf-view.html").setViewName("pf/ppf-view");

        // APY-NPS.md: Atal Pension Yojana and National Pension System, under Fixed Income.
        registry.addViewController("/pf/apy-account.html").setViewName("pf/apy-account");
        registry.addViewController("/pf/apy-view.html").setViewName("pf/apy-view");
        registry.addViewController("/pf/nps-account.html").setViewName("pf/nps-account");
        registry.addViewController("/pf/nps-valuation.html").setViewName("pf/nps-valuation");
        registry.addViewController("/pf/nps-view.html").setViewName("pf/nps-view");

        registry.addViewController("/mutualfunds/mf-sip-form.html").setViewName("mutualfunds/mf-sip-form");
        registry.addViewController("/mutualfunds/mf-view.html").setViewName("mutualfunds/mf-view");
        registry.addViewController("/mutualfunds/mf-portfolio.html").setViewName("mutualfunds/mf-portfolio");
        registry.addViewController("/mutualfunds/mf-portfolio-detail.html").setViewName("mutualfunds/mf-portfolio-detail");
        registry.addViewController("/mutualfunds/mf-portfolio-transactions.html")
                .setViewName("mutualfunds/mf-portfolio-transactions");
        registry.addViewController("/mutualfunds/mf-import.html").setViewName("mutualfunds/mf-import");
        registry.addViewController("/mutualfunds/mf-summary-import.html").setViewName("mutualfunds/mf-summary-import");
        registry.addViewController("/mutualfunds/mf-import-view.html").setViewName("mutualfunds/mf-import-view");

        // SC_V1: the single-page Smallcase entry and report screen.
        registry.addViewController("/smallcases/smallcase-report.html")
                .setViewName("smallcases/smallcase-report");
        // SC_V3 #7: the Smallcase scheme setup screen.
        registry.addViewController("/smallcases/smallcase-setup.html")
                .setViewName("smallcases/smallcase-setup");
        // SHARE_V4 #5: Smallcase investment vs return report.
        registry.addViewController("/smallcases/smallcase-investment-report.html")
                .setViewName("smallcases/smallcase-investment-report");

        // SHARE_V1: Import Share Price and My Share Holdings.
        registry.addViewController("/shares/import-share-price.html")
                .setViewName("shares/import-share-price");
        registry.addViewController("/shares/share-holdings.html")
                .setViewName("shares/share-holdings");
        // SHARE_V3 2: Share Holding Configuration screen.
        registry.addViewController("/shares/share-holding-config.html")
                .setViewName("shares/share-holding-config");
        // SHARE_V4 #5: Shares investment vs return report.
        registry.addViewController("/shares/share-investment-report.html")
                .setViewName("shares/share-investment-report");
        // SHARE_V6: Market Share Price Feed and Review Market Price Feed.
        registry.addViewController("/shares/market-share-price-feed.html")
                .setViewName("shares/market-share-price-feed");
        registry.addViewController("/shares/review-market-price-feed.html")
                .setViewName("shares/review-market-price-feed");

        // MP_V1 #2/#6: Monthly Planner - earnings, spending and the cash-flow report.
        registry.addViewController("/planner/planner-earnings.html").setViewName("planner/planner-earnings");
        registry.addViewController("/planner/planner-spending.html").setViewName("planner/planner-spending");
        registry.addViewController("/planner/planner-cashflow.html").setViewName("planner/planner-cashflow");
    }
}
