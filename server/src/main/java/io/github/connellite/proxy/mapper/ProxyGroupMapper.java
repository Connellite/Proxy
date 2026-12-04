package io.github.connellite.proxy.mapper;

import io.github.connellite.proxy.client.rpc.dto.ProxyGroupRowGWTDTO;
import io.github.connellite.proxy.model.ProxyGroup;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.IGNORE,
        unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface ProxyGroupMapper {

    @Mapping(target = "imported", constant = "true")
    ProxyGroupRowGWTDTO toRow(ProxyGroup group);

    List<ProxyGroupRowGWTDTO> toRows(List<ProxyGroup> groups);
}
