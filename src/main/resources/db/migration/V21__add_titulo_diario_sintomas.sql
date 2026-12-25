-- Registros antigos ficam sem titulo: neles, o texto digitado como titulo foi gravado em intensidade
ALTER TABLE diario_sintomas ADD COLUMN titulo VARCHAR(255);
