<?php

namespace App\Command;

use App\Service\DataExportService;
use Doctrine\ORM\EntityManagerInterface;
use Symfony\Component\Console\Attribute\AsCommand;
use Symfony\Component\Console\Command\Command;
use Symfony\Component\Console\Input\InputInterface;
use Symfony\Component\Console\Input\InputOption;
use Symfony\Component\Console\Output\OutputInterface;
use Symfony\Component\Console\Style\SymfonyStyle;
use TdmSistemasWeb\CoreBundle\Entity\User;

/**
 * Exports one user's training data in the JSON format the Android app imports
 * (Ajustes → Importar JSON). The same export is available in the web UI at /export.
 */
#[AsCommand(
    name: 'app:export-json',
    description: 'Export a user\'s training types, trainings and events as JSON for the Android app',
)]
class ExportJsonCommand extends Command
{
    public function __construct(
        private readonly EntityManagerInterface $em,
        private readonly DataExportService $exporter,
    ) {
        parent::__construct();
    }

    protected function configure(): void
    {
        $this
            ->addOption('email', null, InputOption::VALUE_REQUIRED, 'Email of the user to export')
            ->addOption('output', 'o', InputOption::VALUE_REQUIRED, 'File to write to (default: stdout)');
    }

    protected function execute(InputInterface $input, OutputInterface $output): int
    {
        $io = new SymfonyStyle($input, $output);

        $email = $input->getOption('email');
        $repo = $this->em->getRepository(User::class);
        $user = $email ? $repo->findOneBy(['email' => $email]) : null;

        if ($email && !$user) {
            $io->error(sprintf('No user found with email "%s".', $email));
            return Command::FAILURE;
        }
        if (!$user) {
            $users = $repo->findAll();
            if (count($users) !== 1) {
                $io->error('Several users exist: pass --email to choose one.');
                return Command::FAILURE;
            }
            $user = $users[0];
        }

        $data = $this->exporter->export($user);
        $json = $this->exporter->encode($data);

        $file = $input->getOption('output');
        if ($file) {
            file_put_contents($file, $json);
            $io->success(sprintf(
                'Exported %d trainings, %d types and %d events to %s.',
                count($data['trainings']),
                count($data['trainingTypes']),
                count($data['events']),
                $file,
            ));
        } else {
            $output->writeln($json);
        }

        return Command::SUCCESS;
    }
}
