package com.projeto.AsmatchSpace.app.Domain.Diario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

public record DadosCadastroDiario(
        @NotNull LocalDate data,
        @NotNull LocalTime horario,
        // Opcional: versões antigas do app não enviam
        @Size(max = 255, message = "Título muito longo") String titulo,
        @NotBlank @Size(max = 255, message = "Intensidade muito longa") String intensidade,
        @NotBlank String descricao
) {}
