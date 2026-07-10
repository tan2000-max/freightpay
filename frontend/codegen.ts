import type { CodegenConfig } from "@graphql-codegen/cli";

const config: CodegenConfig = {
  schema: "../backend/src/main/resources/graphql/**/*.graphqls",
  documents: ["src/**/*.graphql"],
  ignoreNoDocuments: true,
  generates: {
    "src/graphql/generated/": {
      preset: "client",
      presetConfig: {
        fragmentMasking: false,
      },
      config: {
        scalars: {
          BigDecimal: "string",
          Date: "string",
          DateTime: "string",
          Long: "number",
        },
      },
    },
  },
};

export default config;
