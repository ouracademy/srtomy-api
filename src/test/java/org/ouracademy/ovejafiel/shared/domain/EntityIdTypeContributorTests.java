package org.ouracademy.ovejafiel.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.List;
import org.hibernate.boot.model.TypeContributions;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.descriptor.java.spi.JavaTypeRegistry;
import org.hibernate.type.spi.TypeConfiguration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class EntityIdTypeContributorTests {

  @Test
  void registersAJavaTypeForEveryEntityIdClass() {
    var typeContributions = mock(TypeContributions.class);
    var typeConfiguration = mock(TypeConfiguration.class);
    var javaTypeRegistry = mock(JavaTypeRegistry.class);
    when(typeContributions.getTypeConfiguration()).thenReturn(typeConfiguration);
    when(typeConfiguration.getJavaTypeRegistry()).thenReturn(javaTypeRegistry);

    new EntityIdTypeContributor().contribute(typeContributions, mock(ServiceRegistry.class));

    @SuppressWarnings("unchecked")
    ArgumentCaptor<JavaType<?>> captor = ArgumentCaptor.forClass(JavaType.class);
    verify(javaTypeRegistry, atLeastOnce()).addDescriptor(captor.capture());

    // Read from the code, not a hand-written list: two branches that each add an id cannot leave it
    // stale, and an id nobody registers fails here.
    assertThat(captor.getAllValues())
        .<Class<?>>extracting(JavaType::getJavaTypeClass)
        .containsExactlyInAnyOrderElementsOf(entityIdClasses());
  }

  private static List<Class<?>> entityIdClasses() {
    return new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("org.ouracademy.ovejafiel")
            .stream()
            .filter(type -> !type.isInterface() && type.isAssignableTo(EntityId.class))
            .<Class<?>>map(JavaClass::reflect)
            .toList();
  }
}
