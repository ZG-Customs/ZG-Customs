package hr.fer.zgcustoms.subscriptions;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(StripeProperties.class)
public class SubscriptionsConfig {
    @Bean
    @ConditionalOnMissingBean
    Clock subscriptionClock() {
        return Clock.systemUTC();
    }
}
