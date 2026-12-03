import mysql, { type Pool } from 'mysql2/promise';

export interface DbConfig {
  host: string;
  port: number;
  database: string;
  user: string;
  password: string;
}

export function getDbConfigFromEnv(): DbConfig {
  return {
    host: process.env.DB_HOST ?? 'localhost',
    port: Number(process.env.DB_PORT ?? 3306),
    database: process.env.DB_NAME ?? 'images',
    user: process.env.DB_USER ?? 'root',
    password: process.env.DB_PASSWORD ?? '',
  };
}

export function createDbPool(config: DbConfig = getDbConfigFromEnv()): Pool {
  return mysql.createPool({
    host: config.host,
    port: config.port,
    database: config.database,
    user: config.user,
    password: config.password,
    waitForConnections: true,
    connectionLimit: 10,
    timezone: 'Z',
    allowPublicKeyRetrieval: true,
  });
}

const CREATE_IMAGES_TABLE_SQL = `
  CREATE TABLE IF NOT EXISTS images (
    id CHAR(36) PRIMARY KEY,
    patient_fhir_id VARCHAR(64) NOT NULL,
    uploaded_by_user_id CHAR(36) NOT NULL,
    uploaded_by_name VARCHAR(255) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    mime_type VARCHAR(50) NOT NULL,
    size_bytes INT UNSIGNED NOT NULL,
    original_image_id CHAR(36) NULL,
    image_data MEDIUMBLOB NOT NULL,
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT chk_patient_fhir_id CHECK (CHAR_LENGTH(TRIM(patient_fhir_id)) > 0),
    CONSTRAINT chk_uploaded_by_name CHECK (CHAR_LENGTH(TRIM(uploaded_by_name)) > 0),
    CONSTRAINT chk_file_name CHECK (CHAR_LENGTH(TRIM(file_name)) > 0),
    CONSTRAINT chk_mime_type CHECK (mime_type IN ('image/png', 'image/jpeg', 'image/webp')),
    CONSTRAINT chk_size_bytes CHECK (size_bytes > 0 AND size_bytes <= 10485760),
    CONSTRAINT chk_original_not_self CHECK (original_image_id IS NULL OR original_image_id <> id),
    CONSTRAINT fk_original_image FOREIGN KEY (original_image_id) REFERENCES images(id) ON DELETE RESTRICT
  )
`;

export async function initDb(
  pool: Pool,
  options: { maxRetries?: number; retryDelayMs?: number } = {},
): Promise<void> {
  const maxRetries = options.maxRetries ?? 10;
  const retryDelayMs = options.retryDelayMs ?? 2000;

  for (let attempt = 1; attempt <= maxRetries; attempt++) {
    try {
      await pool.execute(CREATE_IMAGES_TABLE_SQL);
      console.log('Database initialized (images table ready)');
      return;
    } catch (err) {
      if (attempt === maxRetries) {
        throw err;
      }
      console.warn(
        `Database not ready (attempt ${attempt}/${maxRetries}): ${err instanceof Error ? err.message : String(err)}. Retrying in ${retryDelayMs}ms...`,
      );
      await new Promise((resolve) => setTimeout(resolve, retryDelayMs));
    }
  }
}
