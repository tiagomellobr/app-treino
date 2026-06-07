<?php

namespace App\Controller;

use App\Entity\Event;
use App\Form\EventFormType;
use App\Repository\EventRepository;
use Doctrine\ORM\EntityManagerInterface;
use Symfony\Bundle\FrameworkBundle\Controller\AbstractController;
use Symfony\Component\HttpFoundation\Request;
use Symfony\Component\HttpFoundation\Response;
use Symfony\Component\Routing\Attribute\Route;
use Symfony\Component\Security\Http\Attribute\IsGranted;

#[IsGranted('ROLE_USER')]
#[Route('/events', name: 'app_event_')]
class EventController extends AbstractController
{
    #[Route('', name: 'index')]
    public function index(EventRepository $repo): Response
    {
        return $this->render('event/index.html.twig', [
            'events' => $repo->findByUser($this->getUser()),
        ]);
    }

    #[Route('/new', name: 'new', methods: ['GET', 'POST'])]
    public function new(Request $request, EntityManagerInterface $em): Response
    {
        $event = new Event();
        $event->setDate(new \DateTimeImmutable('today'));

        $form = $this->createForm(EventFormType::class, $event);
        $form->handleRequest($request);

        if ($form->isSubmitted() && $form->isValid()) {
            $event->setUser($this->getUser());
            $em->persist($event);
            $em->flush();

            $this->addFlash('success', 'Evento criado.');
            return $this->redirectToRoute('app_event_index');
        }

        return $this->render('event/new.html.twig', ['form' => $form]);
    }

    #[Route('/{id}/edit', name: 'edit', methods: ['GET', 'POST'])]
    public function edit(int $id, Request $request, EntityManagerInterface $em, EventRepository $repo): Response
    {
        $event = $repo->findOneByUserAndId($this->getUser(), $id);
        if (!$event) {
            throw $this->createNotFoundException();
        }

        $form = $this->createForm(EventFormType::class, $event);
        $form->handleRequest($request);

        if ($form->isSubmitted() && $form->isValid()) {
            $em->flush();
            $this->addFlash('success', 'Evento atualizado.');
            return $this->redirectToRoute('app_event_index');
        }

        return $this->render('event/edit.html.twig', [
            'form'  => $form,
            'event' => $event,
        ]);
    }

    #[Route('/{id}/delete', name: 'delete', methods: ['POST'])]
    public function delete(int $id, Request $request, EntityManagerInterface $em, EventRepository $repo): Response
    {
        $event = $repo->findOneByUserAndId($this->getUser(), $id);
        if (!$event) {
            throw $this->createNotFoundException();
        }

        if ($this->isCsrfTokenValid('delete-event-' . $id, $request->request->getString('_token'))) {
            $em->remove($event);
            $em->flush();
            $this->addFlash('success', 'Evento removido.');
        }

        return $this->redirectToRoute('app_event_index');
    }
}
