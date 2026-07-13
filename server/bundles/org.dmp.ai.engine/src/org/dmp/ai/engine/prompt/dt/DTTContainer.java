package org.dmp.ai.engine.prompt.dt;

import java.util.List;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.tools.transfer.database.DatabaseMappingAttribute;
import org.jkiss.dbeaver.tools.transfer.database.DatabaseMappingContainer;
import org.jkiss.utils.function.ThrowableFunction;

public record DTTContainer(DatabaseMappingContainer container, ThrowableFunction<Integer, List<Object[]>, DBException> sampleRowsSupplier) {
   public String asString(boolean withRows) throws DBException {
      StringBuilder builder = new StringBuilder();
      builder.append("CREATE TABLE ").append(this.container.getSource().getName()).append(" (");

      for (DatabaseMappingAttribute attributeMapping : this.container.getAttributeMappings()) {
         builder.append(attributeMapping.getSource().getName()).append(" ").append(attributeMapping.getSourceType()).append(", ");
      }

      if (!builder.isEmpty()) {
         builder.setLength(builder.length() - 2);
      }

      builder.append(");");
      if (!withRows) {
         return builder.toString();
      } else {
         for (Object[] row : this.sampleRowsSupplier.apply(10)) {
            builder.append("\nINSERT INTO ").append(this.container.getSource().getName()).append(" VALUES (");

            for (Object value : row) {
               if (value instanceof String) {
                  builder.append("'").append(value).append("', ");
               } else {
                  builder.append(value).append(", ");
               }
            }

            if (!builder.isEmpty()) {
               builder.setLength(builder.length() - 2);
            }

            builder.append(");");
         }

         return builder.toString();
      }
   }
}
