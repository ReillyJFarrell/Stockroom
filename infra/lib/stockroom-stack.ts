import { fileURLToPath } from "node:url";
import { CfnOutput, Duration, RemovalPolicy, Stack, type StackProps } from "aws-cdk-lib";
import { type CfnStage, HttpApi } from "aws-cdk-lib/aws-apigatewayv2";
import { HttpLambdaIntegration } from "aws-cdk-lib/aws-apigatewayv2-integrations";
import {
  Alarm,
  ComparisonOperator,
  Dashboard,
  GraphWidget,
  TreatMissingData,
} from "aws-cdk-lib/aws-cloudwatch";
import { SnsAction } from "aws-cdk-lib/aws-cloudwatch-actions";
import { Architecture, LoggingFormat, Runtime } from "aws-cdk-lib/aws-lambda";
import { NodejsFunction, OutputFormat } from "aws-cdk-lib/aws-lambda-nodejs";
import { LogGroup, RetentionDays } from "aws-cdk-lib/aws-logs";
import { Topic } from "aws-cdk-lib/aws-sns";
import { EmailSubscription } from "aws-cdk-lib/aws-sns-subscriptions";
import { StringParameter } from "aws-cdk-lib/aws-ssm";
import type { Construct } from "constructs";

const apiDir = fileURLToPath(new URL("../../api", import.meta.url));

/** Created by hand, because CloudFormation can't create encrypted parameters. */
export const DATABASE_URL_PARAMETER = "/stockroom/database-url";

export interface StockroomStackProps extends StackProps {
  authIssuer: string;
  authAudience: string;
  /** Gets an email when an alarm goes off. */
  alarmEmail?: string | undefined;
}

export class StockroomStack extends Stack {
  constructor(scope: Construct, id: string, props: StockroomStackProps) {
    super(scope, id, props);

    const apiFunction = new NodejsFunction(this, "ApiFunction", {
      entry: `${apiDir}/src/lambda.ts`,
      projectRoot: apiDir,
      depsLockFilePath: `${apiDir}/package-lock.json`,
      runtime: Runtime.NODEJS_24_X,
      architecture: Architecture.ARM_64,
      memorySize: 512,
      timeout: Duration.seconds(15),
      loggingFormat: LoggingFormat.JSON,
      logGroup: new LogGroup(this, "ApiLogs", {
        retention: RetentionDays.ONE_MONTH,
        removalPolicy: RemovalPolicy.DESTROY,
      }),
      environment: {
        DATABASE_URL_PARAMETER,
        AUTH_ISSUER: props.authIssuer,
        AUTH_AUDIENCE: props.authAudience,
        NODE_OPTIONS: "--enable-source-maps",
      },
      bundling: {
        format: OutputFormat.ESM,
        minify: true,
        sourceMap: true,
        // pg is CommonJS and calls require() for Node's own modules.
        banner:
          "import { createRequire } from 'node:module'; const require = createRequire(import.meta.url);",
      },
    });
    StringParameter.fromSecureStringParameterAttributes(this, "DatabaseUrl", {
      parameterName: DATABASE_URL_PARAMETER,
    }).grantRead(apiFunction);

    const httpApi = new HttpApi(this, "HttpApi", {
      defaultIntegration: new HttpLambdaIntegration("ApiIntegration", apiFunction),
    });
    // Caps the bill if someone floods the public URL.
    const stage = httpApi.defaultStage?.node.defaultChild as CfnStage;
    stage.defaultRouteSettings = { throttlingRateLimit: 20, throttlingBurstLimit: 40 };

    const period = Duration.minutes(5);
    const requests = httpApi.metricCount({ period, statistic: "Sum" });
    const serverErrors = httpApi.metricServerError({ period, statistic: "Sum" });
    const clientErrors = httpApi.metricClientError({ period, statistic: "Sum" });
    const typicalLatency = httpApi.metricLatency({ period, statistic: "p50" });
    const slowLatency = httpApi.metricLatency({ period, statistic: "p95" });

    const alarms = [
      new Alarm(this, "ServerErrorsAlarm", {
        alarmDescription: "The API answered with 5 or more server errors in 5 minutes",
        metric: serverErrors,
        threshold: 5,
        evaluationPeriods: 1,
        comparisonOperator: ComparisonOperator.GREATER_THAN_OR_EQUAL_TO_THRESHOLD,
        treatMissingData: TreatMissingData.NOT_BREACHING,
      }),
      new Alarm(this, "SlowResponsesAlarm", {
        alarmDescription: "1 in 20 requests took over 3 seconds for 15 minutes",
        metric: slowLatency,
        threshold: 3000,
        evaluationPeriods: 3,
        treatMissingData: TreatMissingData.NOT_BREACHING,
      }),
    ];
    if (props.alarmEmail) {
      const topic = new Topic(this, "AlarmTopic");
      topic.addSubscription(new EmailSubscription(props.alarmEmail));
      for (const alarm of alarms) alarm.addAlarmAction(new SnsAction(topic));
    }

    new Dashboard(this, "Dashboard", {
      dashboardName: "Stockroom",
      widgets: [
        [
          new GraphWidget({ title: "Requests", left: [requests], width: 8 }),
          new GraphWidget({
            title: "Errors",
            left: [serverErrors, clientErrors],
            width: 8,
          }),
          new GraphWidget({
            title: "Latency (ms)",
            left: [typicalLatency, slowLatency],
            width: 8,
          }),
        ],
      ],
    });

    new CfnOutput(this, "ApiUrl", { value: httpApi.apiEndpoint });
  }
}
