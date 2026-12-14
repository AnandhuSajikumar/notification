//package com.nodev.notification.bl.service;
//
//import com.nodev.notification.bl.entity.Template;
//import com.nodev.notification.bl.entity.TemplateVersion;
//import com.nodev.notification.bl.entity.Tenant;
//import com.nodev.notification.bl.entity.enums.Channel;
//import com.nodev.notification.bl.entity.enums.TemplateStatus;
//import com.nodev.notification.bl.entity.enums.TemplateType;
//import com.nodev.notification.bl.entity.enums.TemplateVersionStatus;
//import com.nodev.notification.bl.repository.TemplateRepository;
//import com.nodev.notification.bl.repository.TemplateVersionRepository;
//import com.nodev.notification.bl.repository.TenantRepository;
//import com.nodev.notification.bl.template.MessageBuilder;
//import com.nodev.notification.bl.template.MessageBuilderRegistry;
//import com.nodev.notification.exceptionHandler.InvalidTemplateStateException;
//import com.nodev.notification.exceptionHandler.TemplateKeyTakenException;
//import com.nodev.notification.exceptionHandler.TemplateNotFoundException;
//import com.nodev.notification.exceptionHandler.UnsupportedChannelException;
//import org.junit.jupiter.api.BeforeEach;
//import org.junit.jupiter.api.Test;
//import org.mockito.ArgumentCaptor;
//import org.mockito.InOrder;
//import org.springframework.test.util.ReflectionTestUtils;
//
//import java.util.List;
//import java.util.Map;
//import java.util.Optional;
//import java.util.Set;
//
//import static org.assertj.core.api.Assertions.assertThat;
//import static org.assertj.core.api.Assertions.assertThatThrownBy;
//import static org.mockito.ArgumentMatchers.any;
//import static org.mockito.Mockito.doReturn;
//import static org.mockito.Mockito.doThrow;
//import static org.mockito.Mockito.inOrder;
//import static org.mockito.Mockito.mock;
//import static org.mockito.Mockito.never;
//import static org.mockito.Mockito.verify;
//import static org.mockito.Mockito.when;
//
//class TemplateServiceTest {
//
//    private static final Long TENANT_ID = 7L;
//    private static final String KEY = "login-otp";
//    private static final Map<String, Object> CONTENT = Map.of("text", "Your code is {{code}}");
//
//    private final TenantRepository tenantRepository = mock(TenantRepository.class);
//    private final TemplateRepository templateRepository = mock(TemplateRepository.class);
//    private final TemplateVersionRepository versionRepository = mock(TemplateVersionRepository.class);
//    private final MessageBuilderRegistry registry = mock(MessageBuilderRegistry.class);
//    @SuppressWarnings("unchecked")
//    private final MessageBuilder<Object> builder = mock(MessageBuilder.class);
//
//    private TemplateService service;
//    private Tenant tenant;
//    private Template template;
//
//    @BeforeEach
//    void setUp() {
//        service = new TemplateService(tenantRepository, templateRepository, versionRepository, registry);
//
//        tenant = new Tenant("Acme");
//        ReflectionTestUtils.setField(tenant, "id", TENANT_ID);
//        template = new Template(tenant, KEY, Channel.SMS, TemplateType.OTP, "Login OTP");
//        ReflectionTestUtils.setField(template, "id", 10L);
//
//        // doReturn: the registry method returns MessageBuilder<?>, which when() cannot type-check.
//        doReturn(builder).when(registry).forChannel(Channel.SMS);
//        when(builder.validate(any())).thenReturn(Set.of("code"));
//        when(tenantRepository.findById(TENANT_ID)).thenReturn(Optional.of(tenant));
//        when(templateRepository.findForUpdate(TENANT_ID, KEY)).thenReturn(Optional.of(template));
//        when(versionRepository.save(any(TemplateVersion.class))).thenAnswer(call -> call.getArgument(0));
//    }
//
//    private TemplateVersion version(int number, boolean published, boolean live) {
//        TemplateVersion version = new TemplateVersion(template, number, CONTENT);
//        if (published) {
//            version.publish(List.of("code"));
//        }
//        if (live) {
//            version.markLive();
//        }
//        when(versionRepository.findByTemplate_IdAndVersionNumber(10L, number)).thenReturn(Optional.of(version));
//        return version;
//    }
//
//    // ---- createTemplate ----
//
//    @Test
//    void createTemplate_createsVersionOneAlreadyPublishedAndLive() {
//        when(templateRepository.findByTenant_IdAndTemplateKey(TENANT_ID, KEY)).thenReturn(Optional.empty());
//
//        service.createTemplate(TENANT_ID, KEY, Channel.SMS, TemplateType.OTP, "Login OTP", CONTENT);
//
//        ArgumentCaptor<TemplateVersion> saved = ArgumentCaptor.forClass(TemplateVersion.class);
//        verify(versionRepository).save(saved.capture());
//        assertThat(saved.getValue().getVersionNumber()).isEqualTo(1);
//        assertThat(saved.getValue().getStatus()).isEqualTo(TemplateVersionStatus.PUBLISHED);
//        assertThat(saved.getValue().isLive()).isTrue();
//        assertThat(saved.getValue().getRequiredPlaceholders()).containsExactly("code");
//    }
//
//    @Test
//    void createTemplate_unsupportedChannel_isRejectedBeforeAnythingIsStored() {
//        doThrow(new UnsupportedChannelException(Channel.PUSH)).when(registry).forChannel(Channel.PUSH);
//
//        assertThatThrownBy(() -> service.createTemplate(TENANT_ID, KEY, Channel.PUSH, TemplateType.OTP, "x", CONTENT))
//                .isInstanceOf(UnsupportedChannelException.class);
//
//        verify(templateRepository, never()).saveAndFlush(any());
//    }
//
//    @Test
//    void createTemplate_keyAlreadyTaken_isRejected_evenIfTheOldTemplateIsArchived() {
//        template.archive();
//        when(templateRepository.findByTenant_IdAndTemplateKey(TENANT_ID, KEY)).thenReturn(Optional.of(template));
//
//        assertThatThrownBy(() -> service.createTemplate(TENANT_ID, KEY, Channel.SMS, TemplateType.OTP, "x", CONTENT))
//                .isInstanceOf(TemplateKeyTakenException.class);
//    }
//
//    // ---- versions ----
//
//    @Test
//    void createDraftVersion_usesTheNextVersionNumber() {
//        when(versionRepository.findMaxVersionNumber(10L)).thenReturn(3);
//
//        TemplateVersion draft = service.createDraftVersion(TENANT_ID, KEY, CONTENT);
//
//        assertThat(draft.getVersionNumber()).isEqualTo(4);
//        assertThat(draft.getStatus()).isEqualTo(TemplateVersionStatus.DRAFT);
//        assertThat(draft.isLive()).isFalse();
//    }
//
//    @Test
//    void publishVersion_storesPlaceholdersAndDoesNotMakeItLive() {
//        TemplateVersion draft = version(2, false, false);
//
//        TemplateVersion published = service.publishVersion(TENANT_ID, KEY, 2);
//
//        assertThat(published).isSameAs(draft);
//        assertThat(published.getStatus()).isEqualTo(TemplateVersionStatus.PUBLISHED);
//        assertThat(published.getRequiredPlaceholders()).containsExactly("code");
//        assertThat(published.isLive()).isFalse();
//    }
//
//    @Test
//    void updateDraft_aPublishedVersionCannotBeEdited() {
//        version(1, true, true);
//
//        assertThatThrownBy(() -> service.updateDraft(TENANT_ID, KEY, 1, CONTENT))
//                .isInstanceOf(InvalidTemplateStateException.class);
//    }
//
//    // ---- going live ----
//
//    @Test
//    void makeLive_clearsAndFlushesTheOldLiveVersionBeforeSettingTheNewOne() {
//        TemplateVersion old = version(1, true, true);
//        TemplateVersion target = version(2, true, false);
//        when(versionRepository.findLiveVersion(10L)).thenReturn(Optional.of(old));
//
//        service.makeLive(TENANT_ID, KEY, 2);
//
//        // The one-live-version index is checked per statement, so this ORDER is the point.
//        InOrder order = inOrder(versionRepository);
//        order.verify(versionRepository).saveAndFlush(old);
//        order.verify(versionRepository).save(target);
//        assertThat(old.isLive()).isFalse();
//        assertThat(target.isLive()).isTrue();
//    }
//
//    @Test
//    void makeLive_aDraftIsRejected_andTheCurrentLiveVersionIsLeftAlone() {
//        TemplateVersion old = version(1, true, true);
//        version(2, false, false);
//        when(versionRepository.findLiveVersion(10L)).thenReturn(Optional.of(old));
//
//        assertThatThrownBy(() -> service.makeLive(TENANT_ID, KEY, 2))
//                .isInstanceOf(InvalidTemplateStateException.class);
//
//        assertThat(old.isLive()).isTrue();
//        verify(versionRepository, never()).saveAndFlush(any());
//    }
//
//    @Test
//    void makeLive_aVersionThatIsAlreadyLiveChangesNothing() {
//        TemplateVersion live = version(1, true, true);
//
//        assertThat(service.makeLive(TENANT_ID, KEY, 1)).isSameAs(live);
//
//        verify(versionRepository, never()).saveAndFlush(any());
//    }
//
//    // ---- archiving ----
//
//    @Test
//    void archiveVersion_theLiveVersionIsRejectedWithAFriendlyMessage() {
//        version(1, true, true);
//
//        assertThatThrownBy(() -> service.archiveVersion(TENANT_ID, KEY, 1))
//                .isInstanceOf(InvalidTemplateStateException.class)
//                .hasMessageContaining("Make another version live first");
//    }
//
//    @Test
//    void archiveVersion_aNonLiveVersionIsArchived() {
//        TemplateVersion other = version(2, true, false);
//
//        service.archiveVersion(TENANT_ID, KEY, 2);
//
//        assertThat(other.getStatus()).isEqualTo(TemplateVersionStatus.ARCHIVED);
//    }
//
//    // ---- lookups ----
//
//    @Test
//    void getLiveVersion_anArchivedTemplateIsNotFound() {
//        template.archive();
//        when(templateRepository.findByTenant_IdAndTemplateKey(TENANT_ID, KEY)).thenReturn(Optional.of(template));
//
//        assertThatThrownBy(() -> service.getLiveVersion(TENANT_ID, KEY))
//                .isInstanceOf(TemplateNotFoundException.class);
//    }
//
//    @Test
//    void getLiveVersion_returnsTheLiveVersionOfAnActiveTemplate() {
//        TemplateVersion live = version(1, true, true);
//        when(templateRepository.findByTenant_IdAndTemplateKey(TENANT_ID, KEY)).thenReturn(Optional.of(template));
//        when(versionRepository.findLiveVersion(10L)).thenReturn(Optional.of(live));
//
//        assertThat(service.getLiveVersion(TENANT_ID, KEY)).isSameAs(live);
//        assertThat(template.getStatus()).isEqualTo(TemplateStatus.ACTIVE);
//    }
//
//    @Test
//    void anUnknownTemplateKeyIsNotFound_forEveryMutation() {
//        when(templateRepository.findForUpdate(TENANT_ID, "nope")).thenReturn(Optional.empty());
//
//        assertThatThrownBy(() -> service.createDraftVersion(TENANT_ID, "nope", CONTENT))
//                .isInstanceOf(TemplateNotFoundException.class);
//        assertThatThrownBy(() -> service.publishVersion(TENANT_ID, "nope", 1))
//                .isInstanceOf(TemplateNotFoundException.class);
//        assertThatThrownBy(() -> service.makeLive(TENANT_ID, "nope", 1))
//                .isInstanceOf(TemplateNotFoundException.class);
//    }
//}
