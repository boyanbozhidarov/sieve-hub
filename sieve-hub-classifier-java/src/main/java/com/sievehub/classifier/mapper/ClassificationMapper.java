package com.sievehub.classifier.mapper;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;

import com.sievehub.classifier.model.dto.Classification;
import com.sievehub.classifier.model.dto.ItemVerdict;
import com.sievehub.classifier.model.enums.DecidedByEnum;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface ClassificationMapper {

    Classification toClassification(String messageId, ItemVerdict verdict, DecidedByEnum decidedBy, String model);
}
