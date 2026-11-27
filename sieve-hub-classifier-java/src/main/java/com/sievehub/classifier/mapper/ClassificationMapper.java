package com.sievehub.classifier.mapper;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;

import com.sievehub.classifier.domain.Classification;
import com.sievehub.classifier.domain.DecidedByEnum;
import com.sievehub.classifier.llm.ItemVerdict;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface ClassificationMapper {

    Classification toClassification(String messageId, ItemVerdict verdict, DecidedByEnum decidedBy, String model);
}
