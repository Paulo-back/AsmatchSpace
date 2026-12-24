package com.projeto.AsmatchSpace.app.Domain.Diario;

import jakarta.validation.constraints.NotNull;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

public record DadosAtualizarDiario(
        LocalDate data,
        LocalTime horario,
        @Size(max = 255, message = "Título muito longo") String titulo,
        @Size(max = 255, message = "Intensidade muito longa") String intensidade,
        String descricao
) {}

