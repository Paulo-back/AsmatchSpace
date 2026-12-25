package com.projeto.AsmatchSpace.app.Domain.CadastroUsuario;

import com.projeto.AsmatchSpace.app.Domain.endereco.DadosEndereco;
import jakarta.validation.Valid;

import java.time.LocalDate;

public record DadosAtualizarCliente(
        String nome,
        String medicamentos,
        String telefone,
        String sexo,
        LocalDate dataNascimento,
    String problema_respiratorio,
    String cpf,
    String alergias,
    String contatoEmergencia,
    @Valid
    DadosEndereco endereco
            ){
}
