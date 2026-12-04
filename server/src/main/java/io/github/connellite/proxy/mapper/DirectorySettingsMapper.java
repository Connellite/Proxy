package io.github.connellite.proxy.mapper;

import io.github.connellite.proxy.client.rpc.dto.DirectorySettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshAuthModeGWT;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.proxy.ssh.SshAuthMode;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.IGNORE,
        unmappedSourcePolicy = ReportingPolicy.IGNORE,
        imports = StringUtils.class)
public interface DirectorySettingsMapper {

    @Mapping(target = "ldapBindPassword", ignore = true)
    @Mapping(target = "ldapBindPasswordSet",
            expression = "java(StringUtils.isNotEmpty(settings.getLdapBindPassword()))")
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "groups", ignore = true)
    DirectorySettingsGWTDTO toGWTDTO(AppSettings settings);

    @Mapping(target = "ldapBindPassword", ignore = true)
    void apply(@MappingTarget AppSettings settings, DirectorySettingsGWTDTO form);

    /** Blank keeps the stored bind password; a blank filter goes back to its default. */
    @AfterMapping
    default void afterApply(@MappingTarget AppSettings settings, DirectorySettingsGWTDTO form) {
        if (StringUtils.isNotBlank(form.getLdapBindPassword())) {
            settings.setLdapBindPassword(form.getLdapBindPassword());
        }
        AppSettings defaults = new AppSettings();
        if (settings.getLdapGroupFilter() == null) {
            settings.setLdapGroupFilter(defaults.getLdapGroupFilter());
        }
        if (settings.getLdapUserGroupsFilter() == null) {
            settings.setLdapUserGroupsFilter(defaults.getLdapUserGroupsFilter());
        }
        if (settings.getLdapGroupByNameFilter() == null) {
            settings.setLdapGroupByNameFilter(defaults.getLdapGroupByNameFilter());
        }
        if (settings.getLdapUserFilter() == null) {
            settings.setLdapUserFilter(defaults.getLdapUserFilter());
        }
        if (settings.getLdapExternalIdAttribute() == null) {
            settings.setLdapExternalIdAttribute(defaults.getLdapExternalIdAttribute());
        }
        if (settings.getLdapUsernameAttribute() == null) {
            settings.setLdapUsernameAttribute(defaults.getLdapUsernameAttribute());
        }
    }

    default String trimToNull(String value) {
        return StringUtils.trimToNull(value);
    }

    default SshAuthModeGWT toGwt(String mode) {
        return SshAuthModeGWT.valueOf(SshAuthMode.fromWire(mode).name());
    }

    default String fromGwt(SshAuthModeGWT mode) {
        return SshAuthMode.fromWire(mode == null ? null : mode.name()).name();
    }
}
