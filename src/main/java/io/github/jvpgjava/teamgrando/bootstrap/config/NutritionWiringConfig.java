package io.github.jvpgjava.teamgrando.bootstrap.config;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.ConsentRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentChoice;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentPurpose;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentRecord;
import io.github.jvpgjava.teamgrando.media.application.port.out.MediaAssetRepository;
import io.github.jvpgjava.teamgrando.nutrition.adapter.out.ocr.ManualFallbackLabelScanAdapter;
import io.github.jvpgjava.teamgrando.nutrition.application.NutritionFeatureSettings;
import io.github.jvpgjava.teamgrando.nutrition.application.port.in.NutritionUseCase;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.DietPlanRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.LabelScanPort;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.LabelScanRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.MealLogRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.NutritionConsentPort;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.NutritionFoodRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.NutritionMediaPort;
import io.github.jvpgjava.teamgrando.nutrition.application.usecase.NutritionService;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(NutritionFeatureProperties.class)
public class NutritionWiringConfig {

    @Bean
    public NutritionFeatureSettings nutritionFeatureSettings(NutritionFeatureProperties props) {
        return new NutritionFeatureSettings(props.dietPlansEnabled(), props.aiLabelOcrEnabled());
    }

    @Bean
    public LabelScanPort labelScanPort() {
        return new ManualFallbackLabelScanAdapter();
    }

    @Bean
    public NutritionMediaPort nutritionMediaPort(MediaAssetRepository mediaAssetRepository) {
        return assetId ->
                mediaAssetRepository
                        .findById(assetId)
                        .map(asset ->
                                new NutritionMediaPort.MediaInfo(
                                        asset.id(),
                                        asset.ownerId(),
                                        asset.status().name(),
                                        asset.mimeType()));
    }

    @Bean
    public NutritionConsentPort nutritionConsentPort(
            ConsentRepository consentRepository, AccountRepository accountRepository) {
        return new NutritionConsentPort() {
            @Override
            public boolean hasActiveHealthDataSharingConsent(UUID studentId) {
                return consentRepository.findByAccountId(studentId).stream()
                        .filter(c -> c.purpose() == ConsentPurpose.HEALTH_DATA_SHARING)
                        .max(Comparator.comparing(ConsentRecord::recordedAt))
                        .map(c -> c.choice() == ConsentChoice.GRANTED)
                        .orElse(false);
            }

            @Override
            public boolean studentExists(UUID studentId) {
                return accountRepository.findById(studentId).isPresent();
            }

            @Override
            public Optional<String> findAccountTimezone(UUID accountId) {
                return accountRepository.findById(accountId).map(Account::timezone);
            }
        };
    }

    @Bean
    public NutritionUseCase nutritionUseCase(
            NutritionFoodRepository foodRepository,
            LabelScanRepository labelScanRepository,
            MealLogRepository mealLogRepository,
            DietPlanRepository dietPlanRepository,
            LabelScanPort labelScanPort,
            NutritionMediaPort mediaPort,
            NutritionConsentPort consentPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            NutritionFeatureSettings featureSettings) {
        return new NutritionService(
                foodRepository,
                labelScanRepository,
                mealLogRepository,
                dietPlanRepository,
                labelScanPort,
                mediaPort,
                consentPort,
                outboxPublisher,
                auditUseCase,
                transactionPort,
                timeProvider,
                featureSettings);
    }
}
