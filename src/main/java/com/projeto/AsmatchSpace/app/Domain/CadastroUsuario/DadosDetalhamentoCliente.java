package com.projeto.AsmatchSpace.app.Domain.CadastroUsuario;

import com.projeto.AsmatchSpace.app.Domain.endereco.Endereco;

import java.time.LocalDate;

public record DadosDetalhamentoCliente(
        String nome,
        String email,
        String telefone,
        String cpf,
        LocalDate dataNascimento,
        String sexo,
        Endereco endereco,
        String problema_respiratorio,
        String medicamentos,
        String alergias,
        String contatoEmergencia
         ){
   public DadosDetalhamentoCliente(Cliente cliente){
      this(
              cliente.getNome(),
              cliente.getEmail(),
              cliente.getTelefone(),
              cliente.getCpf(),
              cliente.getDataNascimento(),
              cliente.getSexo(),
              cliente.getEndereco(),
              cliente.getProblema_respiratorio(),
              cliente.getMedicamentos(),
              cliente.getAlergias(),
              cliente.getContatoEmergencia()
      );

   }


}
